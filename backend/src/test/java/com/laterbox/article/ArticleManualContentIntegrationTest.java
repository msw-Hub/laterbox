package com.laterbox.article;

import com.laterbox.support.CsrfSupport;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 본문 직접 넣기(FR-18, docs/API.md 22번, Task 111). 막는 사고: 실패 글에 한도를 쓰거나 요약 작업이 안 생기는 것,
 * 다시 넣을 때 본문 행이 중복되거나 옛 AI 요약이 남는 것, 한도만 깎이고 본문은 안 바뀌는 것(롤백),
 * 수집·요약 중인 글을 덮어쓰는 것, 요약 작업이 두 개 생기는 것, 데모·남의 글·CSRF 없는 요청이 통과하는 것,
 * 저장한 악성 HTML이 읽기 화면에 남는 것, 입력·요청 크기 상한이 안 지켜지는 것.
 */
class ArticleManualContentIntegrationTest extends IntegrationTestSupport {

    private static final String ORIGIN = "http://localhost:8080"; // application.yaml 기본 허용 출처
    private static final String PASSWORD = "member-pass-1234";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int MEMBER_LIMIT = 20; // application.yaml의 회원 하루 한도

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcClient jdbcClient;
    @Autowired Clock clock;
    @Autowired TransactionTemplate transactionTemplate;
    @LocalServerPort int port;

    @Test
    void 수집_실패_글에_넣으면_한도를_쓰지_않고_본문이_채워지며_요약_작업이_하나_생긴다() throws Exception {
        // given: 수집 실패 글
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");

        // when, then: API.md 22번 응답 모양
        send(member, id, json("첫 문단\n\n둘째 문단", null, "새 제목"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(id))
                .andExpect(jsonPath("$.data.title").value("새 제목"))
                .andExpect(jsonPath("$.data.extractStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.summaryStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.summaryType").value("EXCERPT"))
                .andExpect(jsonPath("$.data.contentSource").value("MANUAL"))
                .andExpect(jsonPath("$.data.fallbackSummary").value("첫 문단\n둘째 문단"))
                .andExpect(jsonPath("$.data.contentHtml").value("<p>첫 문단</p><p>둘째 문단</p>"))
                .andExpect(jsonPath("$.data.contentTruncated").value(false));
        assertThat(dailyCount(member.id())).isZero();
        assertThat(liveSummarizeJobs(id)).isEqualTo(1);
        assertThat(contentRows(id)).isEqualTo(1);
    }

    @Test
    void 본문이_있는_글에_다시_넣으면_한도_1개를_쓰고_본문_행은_하나로_갱신되며_옛_AI_요약_표시가_사라진다() throws Exception {
        // given: 자동 수집 본문이 있고 AI 요약까지 끝난 글(대체 요약은 메타 설명)
        Member member = newMember();
        long id = insertArticle(member.id(), "COMPLETED", "COMPLETED", "META_DESCRIPTION");
        insertContent(id, "<p>틀린 본문</p>", "메타 설명", "AUTO");

        // when
        send(member, id, json("바른 본문", null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summaryStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.summaryType").value("EXCERPT"))
                .andExpect(jsonPath("$.data.contentSource").value("MANUAL"))
                .andExpect(jsonPath("$.data.contentHtml").value("<p>바른 본문</p>"));

        // then
        assertThat(dailyCount(member.id())).isEqualTo(1);
        assertThat(contentRows(id)).isEqualTo(1);
        assertThat(fallbackType(id)).isEqualTo("EXCERPT");
        assertThat(liveSummarizeJobs(id)).isEqualTo(1);

        // when, then: 읽기 API(9번)도 같은 값이다
        mockMvc.perform(get("/api/articles/" + id).cookie(member.session()))
                .andExpect(jsonPath("$.data.contentSource").value("MANUAL"));
    }

    @Test
    void 요약이_실패한_글에_넣으면_실패한_작업은_두고_새_요약_작업을_만든다() throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), "COMPLETED", "FAILED", "EXCERPT");
        insertContent(id, "<p>옛</p>", "옛", "AUTO");
        insertJob(id, "SUMMARIZE", "FAILED");

        // when
        send(member, id, json("새 본문", null, null)).andExpect(status().isOk());

        // then
        assertThat(liveSummarizeJobs(id)).isEqualTo(1);
        assertThat(totalSummarizeJobs(id)).isEqualTo(2);
    }

    @Test
    void 요약_대기_글은_허용하고_살아_있는_요약_작업은_그대로_두며_재시도_횟수와_재시도_시각도_그대로다() throws Exception {
        // given: 요약 대기 + 재시도 대기 중인 작업(시도 2회)
        Member member = newMember();
        long id = insertArticle(member.id(), "COMPLETED", "PENDING", "EXCERPT");
        insertContent(id, "<p>옛</p>", "옛", "AUTO");
        long jobId = insertJob(id, "SUMMARIZE", "PENDING");
        jdbcClient.sql("UPDATE jobs SET attempt_count = 2, next_retry_at = now() + interval '1 hour' WHERE id = :id")
                .param("id", jobId).update();
        java.sql.Timestamp retryAt = jdbcClient.sql("SELECT next_retry_at FROM jobs WHERE id = :id")
                .param("id", jobId).query(java.sql.Timestamp.class).single();

        // when
        send(member, id, json("새 본문", null, null)).andExpect(status().isOk());

        // then: 작업은 같은 행 하나, 시도 횟수 그대로, 한도 1개 사용
        assertThat(liveSummarizeJobs(id)).isEqualTo(1);
        assertThat(jdbcClient.sql("SELECT attempt_count FROM jobs WHERE id = :id").param("id", jobId)
                .query(Integer.class).single()).isEqualTo(2);
        assertThat(jdbcClient.sql("SELECT next_retry_at FROM jobs WHERE id = :id").param("id", jobId)
                .query(java.sql.Timestamp.class).single()).isEqualTo(retryAt);
        assertThat(dailyCount(member.id())).isEqualTo(1);
    }

    @Test
    void 오늘_한도를_다_쓴_회원도_수집_실패_글에는_넣을_수_있고_한도는_그대로다() throws Exception {
        // given: 20/20을 쓴 회원의 수집 실패 글
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        setDailyCount(member.id(), MEMBER_LIMIT);

        // when, then: 수집 실패 글은 한도를 쓰지 않으므로 막히지 않는다
        send(member, id, json("본문", null, null)).andExpect(status().isOk());
        assertThat(dailyCount(member.id())).isEqualTo(MEMBER_LIMIT);
        assertThat(liveSummarizeJobs(id)).isEqualTo(1);
    }

    @Test
    void 하루_한도에_닿으면_429이고_본문_상태_작업_카운터가_그대로다() throws Exception {
        // given: 오늘 한도를 다 쓴 회원의 본문 있는 글
        Member member = newMember();
        long id = insertArticle(member.id(), "COMPLETED", "COMPLETED", "EXCERPT");
        insertContent(id, "<p>옛</p>", "옛", "AUTO");
        setDailyCount(member.id(), MEMBER_LIMIT);

        // when, then
        send(member, id, json("새 본문", null, "새 제목"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("DAILY_SAVE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.dailyLimit").value(MEMBER_LIMIT));
        assertThat(dailyCount(member.id())).isEqualTo(MEMBER_LIMIT);
        assertThat(contentHtml(id)).isEqualTo("<p>옛</p>");
        assertThat(summaryStatus(id)).isEqualTo("COMPLETED");
        assertThat(liveSummarizeJobs(id)).isZero();
    }

    @Test
    void 한도를_쓴_뒤_다른_단계가_실패하면_한도_본문_상태가_모두_되돌아간다() throws Exception {
        // given: 글 갱신 단계에서 예외를 내는 DB 트리거(한도 차감과 본문 저장 뒤에 실패하게 만든다)
        Member member = newMember();
        long id = insertArticle(member.id(), "COMPLETED", "COMPLETED", "EXCERPT");
        insertContent(id, "<p>옛</p>", "옛", "AUTO");
        jdbcClient.sql("""
                CREATE OR REPLACE FUNCTION fail_manual_update() RETURNS trigger AS $$
                BEGIN
                    IF NEW.id = %d THEN RAISE EXCEPTION '테스트용 강제 실패'; END IF;
                    RETURN NEW;
                END $$ LANGUAGE plpgsql
                """.formatted(id)).update();
        jdbcClient.sql("CREATE TRIGGER trg_fail_manual_update BEFORE UPDATE ON articles "
                + "FOR EACH ROW EXECUTE FUNCTION fail_manual_update()").update();

        try {
            // when, then: 500이고
            send(member, id, json("새 본문", null, null)).andExpect(status().isInternalServerError());
        } finally {
            // 트리거는 반드시 치운다(다른 테스트가 글 갱신에서 실패하지 않게)
            jdbcClient.sql("DROP TRIGGER IF EXISTS trg_fail_manual_update ON articles").update();
            jdbcClient.sql("DROP FUNCTION IF EXISTS fail_manual_update()").update();
        }

        // then: 아무것도 바뀌지 않았다
        assertThat(dailyCount(member.id())).isZero();
        assertThat(contentHtml(id)).isEqualTo("<p>옛</p>");
        assertThat(contentSource(id)).isEqualTo("AUTO");
        assertThat(summaryStatus(id)).isEqualTo("COMPLETED");
        assertThat(liveSummarizeJobs(id)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"PENDING, WAITING", "PROCESSING, WAITING", "COMPLETED, PROCESSING"})
    void 수집_대기_수집_중_요약_중인_글은_409이고_아무것도_바뀌지_않는다(String extract, String summary) throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), extract, summary, "NONE");

        // when, then
        send(member, id, json("본문", null, "제목"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("ARTICLE_CONTENT_LOCKED"));
        assertThat(dailyCount(member.id())).isZero();
        assertThat(contentRows(id)).isZero();
        assertThat(summaryStatus(id)).isEqualTo(summary);
    }

    @Test
    void 같은_실패_글에_동시에_두_번_넣어도_둘_다_성공하고_요약_작업은_하나다() throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        // when: 두 요청이 동시에 들어온다
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return send(member, id, json("동시 본문", null, null)).andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        int first = results.get(0).get(30, TimeUnit.SECONDS);
        int second = results.get(1).get(30, TimeUnit.SECONDS);
        pool.shutdown();

        // then: 둘 다 200. 먼저 처리된 쪽은 한도를 쓰지 않고 나중 쪽은 본문이 있는 글이라 1개를 쓴다(카운터 1)
        assertThat(first).isEqualTo(200);
        assertThat(second).isEqualTo(200);
        assertThat(dailyCount(member.id())).isEqualTo(1);
        assertThat(liveSummarizeJobs(id)).isEqualTo(1);
        assertThat(contentSource(id)).isEqualTo("MANUAL");
        assertThat(contentRows(id)).isEqualTo(1);
    }

    @Test
    void 작업_가져오기가_커밋하기_전에_기다린_본문_넣기는_커밋_뒤_다시_판정해_409다() throws Exception {
        // given: 요약 대기 글과 대기 중인 요약 작업
        Member member = newMember();
        long id = insertArticle(member.id(), "COMPLETED", "PENDING", "EXCERPT");
        insertContent(id, "<p>옛</p>", "옛", "AUTO");
        long jobId = insertJob(id, "SUMMARIZE", "PENDING");
        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        // when: 가져오기가 글·작업을 잠그고 실행 중으로 바꾼 채 커밋하지 않는다(JobClaimService와 같은 갱신)
        Future<?> claimer = pool.submit(() -> transactionTemplate.executeWithoutResult(txStatus -> {
            jdbcClient.sql("SELECT id FROM articles WHERE id = :id FOR UPDATE").param("id", id)
                    .query(Long.class).single();
            jdbcClient.sql("UPDATE articles SET summary_status = 'PROCESSING' WHERE id = :id")
                    .param("id", id).update();
            jdbcClient.sql("""
                    UPDATE jobs SET status = 'PROCESSING', worker_id = 'w', lock_token = gen_random_uuid(),
                                    lease_until = now() + interval '30 minutes' WHERE id = :id
                    """).param("id", jobId).update();
            locked.countDown();
            waitUntilSomeoneWaitsForLock();
        }));
        locked.await(10, TimeUnit.SECONDS);
        Future<Integer> putter = pool.submit(() ->
                send(member, id, json("새 본문", null, null)).andReturn().getResponse().getStatus());

        // then: 가져오기가 커밋된 뒤 본문 넣기는 요약 중이라 409이고 본문·한도는 그대로다
        claimer.get(30, TimeUnit.SECONDS);
        assertThat(putter.get(30, TimeUnit.SECONDS)).isEqualTo(409);
        pool.shutdown();
        assertThat(contentHtml(id)).isEqualTo("<p>옛</p>");
        assertThat(dailyCount(member.id())).isZero();
    }

    @Test
    void 남의_글_없는_글_삭제한_글은_똑같은_404이고_남의_글은_바뀌지_않는다() throws Exception {
        // given
        Member owner = newMember();
        Member other = newMember();
        long othersId = insertArticle(owner.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        long deletedId = insertArticle(other.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        jdbcClient.sql("UPDATE articles SET deleted_at = now() WHERE id = :id").param("id", deletedId).update();

        // when, then
        String forOthers = send(other, othersId, json("가로챈 본문", null, null))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.errorCode").value("ARTICLE_NOT_FOUND"))
                .andReturn().getResponse().getContentAsString();
        String forMissing = send(other, 999_999_999L, json("본문", null, null))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        send(other, deletedId, json("본문", null, null)).andExpect(status().isNotFound());
        assertThat(forOthers).isEqualTo(forMissing);
        assertThat(contentRows(othersId)).isZero();
        assertThat(extractStatus(othersId)).isEqualTo("FAILED");
    }

    @Test
    void 악성_HTML은_저장_뒤_읽기_API에도_남지_않고_상대_링크는_글의_주소_기준이다() throws Exception {
        // given: 주소가 https://example.com/ 아래인 글
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        String html = "<base href=\"https://evil.test/\"><p onclick=\"x()\">안전한 글 <a href=\"/rel\">링크</a></p>"
                + "<script>alert(1)</script><img src=x onerror=alert(1)>";

        // when
        send(member, id, json("안전한 글", html, null)).andExpect(status().isOk());

        // then
        mockMvc.perform(get("/api/articles/" + id).cookie(member.session()))
                .andExpect(jsonPath("$.data.contentHtml", not(containsString("script"))))
                .andExpect(jsonPath("$.data.contentHtml", not(containsString("onerror"))))
                .andExpect(jsonPath("$.data.contentHtml", not(containsString("onclick"))))
                .andExpect(jsonPath("$.data.contentHtml", not(containsString("evil.test"))))
                .andExpect(jsonPath("$.data.contentHtml", containsString("href=\"https://example.com/rel\"")));
    }

    @ParameterizedTest
    @CsvSource({
            "NO_TEXT, text",
            "BLANK_TEXT, text",
            "NBSP_TEXT, text",
            "LONG_TEXT, text",
            "LONG_HTML, html",
            "EMOJI_OVER, text",
            "LONG_TITLE, title"
    })
    void 입력이_비었거나_상한을_넘으면_400이고_글은_바뀌지_않는다(String kind, String field) throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        String body = bodyOf(kind);

        // when, then
        send(member, id, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value(field));
        assertThat(contentRows(id)).isZero();
    }

    // 잘못된 입력 종류별 요청 본문. 길이는 UTF-16 단위다(이모지 하나는 2)
    private String bodyOf(String kind) {
        if (kind.equals("NO_TEXT")) {
            return "{\"html\":\"<p>x</p>\"}";
        }
        if (kind.equals("BLANK_TEXT")) {
            return json("   \n  ", null, null);
        }
        if (kind.equals("NBSP_TEXT")) {
            return json(" 　", null, null);
        }
        if (kind.equals("LONG_TEXT")) {
            return json("가".repeat(1_000_001), null, null);
        }
        if (kind.equals("LONG_HTML")) {
            return json("본문", "<p>" + "가".repeat(1_000_000) + "</p>", null);
        }
        if (kind.equals("EMOJI_OVER")) {
            return json("😀".repeat(500_001), null, null);
        }
        return json("본문", null, "가".repeat(501));
    }

    @Test
    void 숫자가_아닌_글_번호는_400이다() throws Exception {
        Member member = newMember();
        mockMvc.perform(put("/api/articles/abc/content").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).cookie(member.session())
                        .contentType(MediaType.APPLICATION_JSON).content(json("본문", null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void 정확히_상한인_입력은_받고_길면_잘라_저장하며_이모지도_UTF16_기준으로_경계가_같다() throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");

        // when, then: 한글 1,000,000자
        send(member, id, json("가".repeat(1_000_000), null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contentTruncated").value(true));

        // when, then: 이모지 500,000개 = UTF-16 1,000,000단위도 받는다(이제 본문이 있는 글이라 한도 1개를 쓴다)
        send(member, id, json("😀".repeat(500_000), null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.contentTruncated").value(true));
    }

    @Test
    void 제목은_제어문자가_공백이_되고_비면_지금_제목을_유지한다() throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        jdbcClient.sql("UPDATE articles SET title = '기존 제목' WHERE id = :id").param("id", id).update();

        // when, then: 공백뿐인 제목은 유지
        send(member, id, json("본문", null, "  \t ")).andExpect(jsonPath("$.data.title").value("기존 제목"));

        // when, then: 제어문자와 줄바꿈은 공백 하나로
        send(member, id, json("본문", null, "  앞\n뒤\u0007끝  "))
                .andExpect(jsonPath("$.data.title").value("앞 뒤 끝"));
    }

    @Test
    void Content_Length가_8MB를_넘는_요청은_본문을_읽지_않고_400이다() throws Exception {
        // given
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        byte[] huge = new byte[8 * 1024 * 1024 + 1];

        // when, then
        mockMvc.perform(put("/api/articles/" + id + "/content").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).cookie(member.session())
                        .contentType(MediaType.APPLICATION_JSON).header("Content-Length", huge.length).content(huge))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        assertThat(contentRows(id)).isZero();
    }

    @Test
    void 경로를_퍼센트_인코딩해도_8MB_상한을_피하지_못한다() throws Exception {
        // given: content의 c를 %63으로 쓴 같은 경로(컨트롤러는 디코딩한 경로로 찾는다)
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        byte[] huge = new byte[8 * 1024 * 1024 + 1];

        // when, then
        mockMvc.perform(put(java.net.URI.create("/api/articles/" + id + "/%63ontent"))
                        .with(CsrfSupport.validToken(mockMvc)).header("Origin", ORIGIN).cookie(member.session())
                        .contentType(MediaType.APPLICATION_JSON).header("Content-Length", huge.length).content(huge))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @ParameterizedTest
    @CsvSource({"application/json", "application/x-www-form-urlencoded"})
    void 길이를_알리지_않는_chunked_요청이_8MB를_넘으면_400이다(String contentType) throws Exception {
        // given: 실제 포트로 chunked 요청을 보낸다. 세션은 DB에 있어 MockMvc로 받은 것을 그대로 쓴다
        Member member = newMember();
        long id = insertArticle(member.id(), "FAILED", "NOT_AVAILABLE", "NONE");
        String token = UUID.randomUUID().toString();
        byte[] body = new byte[8 * 1024 * 1024 + 1];
        Arrays.fill(body, (byte) 'a');
        // JSON은 8MB를 넘기 전에 문법 오류로 끝나지 않도록 올바른 문자열 시작으로 채운다
        byte[] prefix = "{\"text\":\"".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        System.arraycopy(prefix, 0, body, 0, prefix.length);
        HttpRequest request = HttpRequest
                .newBuilder(URI.create("http://localhost:" + port + "/api/articles/" + id + "/content"))
                .header("Content-Type", contentType).header("Origin", ORIGIN)
                .header("Cookie", "SESSION=" + member.session().getValue() + "; XSRF-TOKEN=" + token)
                .header("X-XSRF-TOKEN", token)
                .PUT(HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body))).build();

        // when
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        // then: 상한 초과는 400 VALIDATION_ERROR(500 아님). 본문은 저장되지 않는다
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("VALIDATION_ERROR");
        assertThat(contentRows(id)).isZero();
    }

    // ---- 도우미 ----

    // 다른 트랜잭션이 잠금을 기다릴 때까지(최대 10초) 기다린다. 기다림이 보이면 커밋해도 된다
    private void waitUntilSomeoneWaitsForLock() {
        for (int i = 0; i < 100; i++) {
            Integer waiting = jdbcClient.sql("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock'")
                    .query(Integer.class).single();
            if (waiting != null && waiting > 0) {
                return;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private ResultActions send(Member member, long articleId, String body) throws Exception {
        return mockMvc.perform(put("/api/articles/" + articleId + "/content").with(CsrfSupport.validToken(mockMvc))
                .header("Origin", ORIGIN).cookie(member.session())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // 요청 JSON을 만든다. null인 칸은 넣지 않는다
    private static String json(String text, String html, String title) {
        StringBuilder sb = new StringBuilder("{\"text\":").append(quote(text));
        if (html != null) {
            sb.append(",\"html\":").append(quote(html));
        }
        if (title != null) {
            sb.append(",\"title\":").append(quote(title));
        }
        return sb.append('}').toString();
    }

    private static String quote(String value) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c < 0x20) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private record Member(Long id, Cookie session) {
    }

    private Member newMember() throws Exception {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        User user = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), "회원",
                UserRole.MEMBER, UserStatus.APPROVED, Instant.now()));
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(CsrfSupport.validToken(mockMvc))
                        .header("Origin", ORIGIN).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return new Member(user.getId(), lastSessionCookie(result));
    }

    private Cookie lastSessionCookie(MvcResult result) {
        String last = null;
        for (String header : result.getResponse().getHeaders("Set-Cookie")) {
            if (header.startsWith("SESSION=")) {
                last = header;
            }
        }
        return new Cookie("SESSION", last.substring("SESSION=".length(), last.indexOf(';')));
    }

    private long insertArticle(Long userId, String extract, String summary, String fallbackType) {
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status,
                                              summary_status, fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :extract, :summary, :fallbackType, false, now(), now())
                        RETURNING id
                        """)
                .param("userId", userId).param("url", url).param("extract", extract).param("summary", summary)
                .param("fallbackType", fallbackType).query(Long.class).single();
    }

    private void insertContent(long articleId, String html, String fallbackSummary, String source) {
        jdbcClient.sql("""
                        INSERT INTO article_contents (article_id, content_html, content_truncated, fallback_summary,
                                                      content_source)
                        VALUES (:id, :html, false, :summary, :source)
                        """)
                .param("id", articleId).param("html", html).param("summary", fallbackSummary)
                .param("source", source).update();
    }

    private long insertJob(long articleId, String type, String status) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:id, :type, :status, 'AUTO', 0, now(), now(), now())
                        RETURNING id
                        """)
                .param("id", articleId).param("type", type).param("status", status).query(Long.class).single();
    }

    private void setDailyCount(Long userId, int count) {
        LocalDate today = LocalDate.ofInstant(clock.instant(), SEOUL);
        jdbcClient.sql("INSERT INTO daily_save_counts (user_id, day, count) VALUES (:u, :d, :c) "
                        + "ON CONFLICT (user_id, day) DO UPDATE SET count = :c")
                .param("u", userId).param("d", today).param("c", count).update();
    }

    private int dailyCount(Long userId) {
        return jdbcClient.sql("SELECT COALESCE(SUM(count), 0) FROM daily_save_counts WHERE user_id = :u")
                .param("u", userId).query(Integer.class).single();
    }

    private int liveSummarizeJobs(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id AND job_type = 'SUMMARIZE' "
                        + "AND status IN ('PENDING', 'PROCESSING')")
                .param("id", articleId).query(Integer.class).single();
    }

    private int totalSummarizeJobs(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM jobs WHERE article_id = :id AND job_type = 'SUMMARIZE'")
                .param("id", articleId).query(Integer.class).single();
    }

    private int contentRows(long articleId) {
        return jdbcClient.sql("SELECT count(*) FROM article_contents WHERE article_id = :id")
                .param("id", articleId).query(Integer.class).single();
    }

    private String contentHtml(long articleId) {
        return jdbcClient.sql("SELECT content_html FROM article_contents WHERE article_id = :id")
                .param("id", articleId).query(String.class).single();
    }

    private String contentSource(long articleId) {
        return jdbcClient.sql("SELECT content_source FROM article_contents WHERE article_id = :id")
                .param("id", articleId).query(String.class).single();
    }

    private String fallbackType(long articleId) {
        return jdbcClient.sql("SELECT fallback_type FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }

    private String summaryStatus(long articleId) {
        return jdbcClient.sql("SELECT summary_status FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }

    private String extractStatus(long articleId) {
        return jdbcClient.sql("SELECT extract_status FROM articles WHERE id = :id")
                .param("id", articleId).query(String.class).single();
    }
}
