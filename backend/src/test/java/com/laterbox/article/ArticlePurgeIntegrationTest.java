package com.laterbox.article;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.service.ArticlePurgeService;
import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 지운 지 오래된 글의 완전 삭제(PRD 6.4, Task 114). 막는 사고: 지우지 않은 글이나 보관 기간이 남은 글까지 사라지는 것,
 * 딸린 행 때문에 삭제가 실패해 지운 글이 계속 쌓이는 것, 실행 중인 작업의 행이 사라지는 것.
 */
class ArticlePurgeIntegrationTest extends IntegrationTestSupport {

    @Autowired ArticlePurgeService articlePurgeService;
    @Autowired UserRepository userRepository;
    @Autowired ArticleRepository articleRepository;
    @Autowired JdbcClient jdbcClient;
    @Autowired Clock clock;

    @Test
    void 보관_기간이_지난_삭제_글만_딸린_행까지_지우고_실행_중인_글은_작업이_끝난_뒤_지운다() {
        // given: 본문·요약·태그·작업이 있는 글 네 개. 지우지 않은 글, 29일 전, 31일 전, 31일 전(작업 실행 중)
        User member = userRepository.save(User.create("p" + UUID.randomUUID().toString().substring(0, 12), "hash",
                "회원", UserRole.MEMBER, UserStatus.APPROVED, clock.instant()));
        long active = insertArticle(member.getId(), null, "COMPLETED");
        long recent = insertArticle(member.getId(), Duration.ofDays(29), "COMPLETED");
        long expired = insertArticle(member.getId(), Duration.ofDays(31), "CANCELLED");
        long processing = insertArticle(member.getId(), Duration.ofDays(31), "PROCESSING");

        // when
        articlePurgeService.purgeExpired();

        // then: 31일 전에 지운 글만 딸린 행까지 사라진다. 남는 글은 글 1 + 작업 1 + 본문 1 + 요약 1 + 태그 1이다
        assertThat(countRows(expired)).isZero();
        assertThat(countRows(active)).isEqualTo(5);
        assertThat(countRows(recent)).isEqualTo(5);
        assertThat(countRows(processing)).isEqualTo(5);

        // when: 실행 중이던 작업이 삭제를 보고 취소로 끝난 뒤 다시 실행한다
        jdbcClient.sql("UPDATE jobs SET status = 'CANCELLED' WHERE article_id = :id").param("id", processing).update();
        articlePurgeService.purgeExpired();

        // then
        assertThat(countRows(processing)).isZero();
        assertThat(countRows(active)).isEqualTo(5);
    }

    /** 딸린 행을 모두 가진 글을 만든다. deletedAgo가 null이면 지우지 않은 글이다. */
    private long insertArticle(Long userId, Duration deletedAgo, String jobStatus) {
        String url = "https://example.com/" + UUID.randomUUID();
        Instant now = clock.instant();
        long id = articleRepository.save(Article.create(userId, url, url, "example.com", now)).getId();
        if (deletedAgo != null) {
            jdbcClient.sql("UPDATE articles SET deleted_at = :at WHERE id = :id")
                    .param("at", Timestamp.from(now.minus(deletedAgo))).param("id", id).update();
        }
        jdbcClient.sql("INSERT INTO article_contents (article_id, content_html, content_truncated) VALUES (:id, '<p>본문</p>', false)")
                .param("id", id).update();
        jdbcClient.sql("""
                        INSERT INTO article_summaries (article_id, line1, line2, line3, is_partial, created_at)
                        VALUES (:id, '하나', '둘', '셋', false, now())
                        """).param("id", id).update();
        jdbcClient.sql("INSERT INTO article_tags (article_id, position, name) VALUES (:id, 1, '태그')")
                .param("id", id).update();
        // 실행 중 작업은 소유자 값이 있어야 한다(ck_jobs_processing_owner)
        jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          worker_id, lock_token, lease_until, created_at, updated_at)
                        VALUES (:id, 'SUMMARIZE', :status, 'AUTO', 1, now(), 'worker-1', gen_random_uuid(),
                                now() + interval '10 minutes', now(), now())
                        """).param("id", id).param("status", jobStatus).update();
        return id;
    }

    /** 글과 딸린 행이 모두 몇 개 남았는지 센다. */
    private int countRows(long articleId) {
        return jdbcClient.sql("""
                        SELECT (SELECT count(*) FROM articles WHERE id = :id)
                             + (SELECT count(*) FROM jobs WHERE article_id = :id)
                             + (SELECT count(*) FROM article_contents WHERE article_id = :id)
                             + (SELECT count(*) FROM article_summaries WHERE article_id = :id)
                             + (SELECT count(*) FROM article_tags WHERE article_id = :id)
                        """).param("id", articleId).query(Integer.class).single();
    }
}
