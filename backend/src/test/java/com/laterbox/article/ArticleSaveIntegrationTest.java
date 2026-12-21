package com.laterbox.article;

import com.laterbox.article.service.ArticleSaveService;
import com.laterbox.global.error.DailyLimitExceededException;
import com.laterbox.global.security.LoginUser;
import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.support.TestClock;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * URL 저장(FR-02, PRD 6.2, Task 035·036, DEVLOG Task 031 확정 시나리오). 막는 사고:
 * 동시 요청으로 한도를 넘기거나 같은 글이 두 번 생기는 것, 한도에 걸린 요청의 글·작업이 남는 것,
 * 남의 저장이 내 한도를 쓰는 것, 허용하지 않는 주소가 저장되는 것.
 */
class ArticleSaveIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int MEMBER_LIMIT = 20; // application.yaml 회원 한도

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ArticleSaveService articleSaveService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    TestClock testClock;

    @Test
    void 새_주소는_202와_수집_작업_같은_주소는_200이고_한도_초과는_429와_dailyLimit이다() throws Exception {
        // given: 관리자의 오늘 카운터를 비워 둔다(다른 테스트와 섞이지 않게)
        Long adminId = userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId();
        setTodayCount(adminId, 0);
        Cookie admin = adminSession();
        String url = "https://Example.com/" + UUID.randomUUID() + "?utm_source=x";

        // when, then: 새 주소는 202, 수집 대기 상태, 작업 하나
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(save(admin, url)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.originalUrl").value(url))
                .andExpect(jsonPath("$.data.source").value("example.com"))
                .andExpect(jsonPath("$.data.extractStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.summaryStatus").value("WAITING"))
                .andExpect(jsonPath("$.data.summaryType").value("NONE"))
                .andReturn().getResponse().getContentAsString(), "$.data.id")).longValue();
        assertThat(jobCount(id)).isEqualTo(1);

        // when, then: 정규화가 같은 주소는 200, 같은 글, 한도와 작업은 그대로
        save(admin, url.replace("?utm_source=x", "#top"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id));
        assertThat(todayCount(adminId)).isEqualTo(1);
        assertThat(jobCount(id)).isEqualTo(1);

        // when, then: 한도에 닿으면 429와 화면에 보여 줄 한도
        setTodayCount(adminId, 50);
        save(admin, "https://example.com/" + UUID.randomUUID())
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("DAILY_SAVE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.dailyLimit").value(50));
    }

    @Test
    void 허용하지_않는_주소는_INVALID_URL_주소가_없으면_VALIDATION_ERROR이고_아무것도_남지_않는다() throws Exception {
        Long adminId = userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId();
        setTodayCount(adminId, 0);
        Cookie admin = adminSession();
        String tooLong = "https://example.com/" + "a".repeat(1981);

        // 차단 대역 IP 직접 표기(Task 046 완료 기준): 루프백, 10진수 한 덩어리, IPv6 루프백
        for (String url : List.of("ftp://example.com/a", "https://example.com:8080/a", "https://user@example.com/a",
                tooLong, "http://127.0.0.1/", "http://2130706433/", "http://[::1]/")) { // secret-scan:allow 루프백 예시
            save(admin, url)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errorCode").value("INVALID_URL"))
                    .andExpect(jsonPath("$.detail").value("올바르지 않거나 허용되지 않는 주소입니다."));
        }
        mockMvc.perform(post("/api/articles").with(CsrfSupport.validToken(mockMvc)).cookie(admin)
                        .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        assertThat(todayCount(adminId)).isZero();
    }

    @Test
    void 한도_1개_전에_다른_주소_3개를_동시에_저장하면_하나만_저장되고_나머지는_글도_작업도_남지_않는다() throws Exception {
        LoginUser member = newMember();
        setTodayCount(member.userId(), MEMBER_LIMIT - 1);

        List<Boolean> results = runConcurrently(3, i -> trySave(member, "https://example.com/c" + i));

        assertThat(results).containsExactlyInAnyOrder(true, false, false);
        assertThat(todayCount(member.userId())).isEqualTo(MEMBER_LIMIT);
        assertThat(articleCount(member.userId())).isEqualTo(1);
        assertThat(jobCountOfUser(member.userId())).isEqualTo(1);
    }

    @Test
    void 같은_주소_2개를_동시에_저장하면_글_하나_차감_한_번이고_202_하나_200_하나다() throws Exception {
        LoginUser member = newMember();

        List<Boolean> created = runConcurrently(2,
                i -> articleSaveService.save(member, "https://example.com/same").created());

        assertThat(created).containsExactlyInAnyOrder(true, false);
        assertThat(articleCount(member.userId())).isEqualTo(1);
        assertThat(todayCount(member.userId())).isEqualTo(1);
        assertThat(jobCountOfUser(member.userId())).isEqualTo(1);
    }

    @Test
    void 다른_사용자는_같은_주소도_각자_저장되고_서로의_한도를_쓰지_않으며_삭제한_글의_주소는_새_글이다() {
        // given: 회원 A는 한도를 다 썼다
        LoginUser a = newMember();
        LoginUser b = newMember();
        setTodayCount(a.userId(), MEMBER_LIMIT);

        // when, then: A는 429, B는 같은 주소를 새 글로 저장하고 A의 카운터는 그대로
        assertThatThrownBy(() -> articleSaveService.save(a, "https://example.com/shared"))
                .isInstanceOf(DailyLimitExceededException.class);
        assertThat(articleSaveService.save(b, "https://example.com/shared").created()).isTrue();
        assertThat(todayCount(a.userId())).isEqualTo(MEMBER_LIMIT);
        assertThat(todayCount(b.userId())).isEqualTo(1);

        // when, then: B가 그 글을 삭제한 뒤 같은 주소를 저장하면 새 글이다
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE user_id = :userId")
                .param("userId", b.userId()).update();
        assertThat(articleSaveService.save(b, "https://example.com/shared").created()).isTrue();
        assertThat(todayCount(b.userId())).isEqualTo(2);
    }

    @Test
    void 관리자와_회원은_각자의_한도가_적용되고_서울_자정이_지나면_다시_저장된다() {
        // given: 회원은 20개, 관리자는 50개에서 막힌다
        LoginUser member = newMember();
        LoginUser admin = new LoginUser(userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId(),
                ADMIN_USERNAME, UserRole.ADMIN);
        setTodayCount(member.userId(), MEMBER_LIMIT);
        setTodayCount(admin.userId(), MEMBER_LIMIT);

        // when, then: 같은 20개에서 회원은 막히고 관리자는 저장된다
        assertThatThrownBy(() -> articleSaveService.save(member, "https://example.com/r1"))
                .isInstanceOfSatisfying(DailyLimitExceededException.class,
                        e -> assertThat(e.getDailyLimit()).isEqualTo(MEMBER_LIMIT));
        assertThat(articleSaveService.save(admin, "https://example.com/" + UUID.randomUUID()).created()).isTrue();
        setTodayCount(admin.userId(), 50);
        assertThatThrownBy(() -> articleSaveService.save(admin, "https://example.com/" + UUID.randomUUID()))
                .isInstanceOfSatisfying(DailyLimitExceededException.class,
                        e -> assertThat(e.getDailyLimit()).isEqualTo(50));

        // when: 서울 시각으로 23:59에서 자정을 넘긴다
        ZonedDateTime now = testClock.instant().atZone(SEOUL);
        ZonedDateTime beforeMidnight = now.toLocalDate().plusDays(1).atStartOfDay(SEOUL).minusMinutes(1);
        testClock.advance(Duration.between(now, beforeMidnight));
        setTodayCount(member.userId(), MEMBER_LIMIT);
        assertThatThrownBy(() -> articleSaveService.save(member, "https://example.com/r2"))
                .isInstanceOf(DailyLimitExceededException.class);
        testClock.advance(Duration.ofMinutes(2));

        // then: 새 날짜의 카운터로 저장된다
        assertThat(articleSaveService.save(member, "https://example.com/r2").created()).isTrue();
        assertThat(todayCount(member.userId())).isEqualTo(1);
    }

    // 저장을 시도해 새 글이면 true, 한도 초과면 false
    private boolean trySave(LoginUser user, String url) {
        try {
            return articleSaveService.save(user, url).created();
        } catch (DailyLimitExceededException e) {
            return false;
        }
    }

    // 작업 count개를 CountDownLatch로 한꺼번에 출발시키고 결과를 모은다
    private <T> List<T> runConcurrently(int count, IndexedTask<T> task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch start = new CountDownLatch(1);
        try {
            // 1. 모든 스레드가 출발 신호를 기다리게 한다
            List<Future<T>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                int index = i;
                Callable<T> callable = () -> {
                    start.await();
                    return task.run(index);
                };
                futures.add(executor.submit(callable));
            }
            // 2. 동시에 출발시키고 결과를 모은다
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    @FunctionalInterface
    private interface IndexedTask<T> {
        T run(int index) throws Exception;
    }

    private LoginUser newMember() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = userRepository.save(User.create(username, "unused-hash", "회원", UserRole.MEMBER,
                UserStatus.APPROVED, Instant.now()));
        return new LoginUser(user.getId(), username, UserRole.MEMBER);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(testClock.instant(), SEOUL);
    }

    private void setTodayCount(Long userId, int count) {
        jdbcClient.sql("""
                        INSERT INTO daily_save_counts (user_id, day, count) VALUES (:userId, :day, :count)
                        ON CONFLICT (user_id, day) DO UPDATE SET count = EXCLUDED.count
                        """)
                .param("userId", userId).param("day", today()).param("count", count).update();
    }

    private int todayCount(Long userId) {
        return jdbcClient.sql("SELECT coalesce(max(count), 0) FROM daily_save_counts WHERE user_id = :userId AND day = :day")
                .param("userId", userId).param("day", today()).query(Integer.class).single();
    }

    private long articleCount(Long userId) {
        return jdbcClient.sql("SELECT count(*) FROM articles WHERE user_id = :userId")
                .param("userId", userId).query(Long.class).single();
    }

    private long jobCount(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id AND job_type = 'EXTRACT'")
                .param("id", articleId).query(Long.class).single();
    }

    private long jobCountOfUser(Long userId) {
        return jdbcClient.sql("SELECT count(*) FROM jobs j JOIN articles a ON a.id = j.article_id WHERE a.user_id = :userId")
                .param("userId", userId).query(Long.class).single();
    }

    private ResultActions save(Cookie session, String url) throws Exception {
        return mockMvc.perform(post("/api/articles").with(CsrfSupport.validToken(mockMvc)).cookie(session)
                .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"" + url + "\"}"));
    }

    private Cookie adminSession() throws Exception {
        ResultActions result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                .with(request -> {
                    request.setRemoteAddr("192.0.2." + (int) (Math.random() * 250)); // 실패 제한이 섞이지 않게
                    return request;
                })
                .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + ADMIN_USERNAME + "\",\"password\":\"" + ADMIN_PASSWORD + "\"}"))
                .andExpect(status().isOk());
        return result.andReturn().getResponse().getCookie("SESSION");
    }
}
