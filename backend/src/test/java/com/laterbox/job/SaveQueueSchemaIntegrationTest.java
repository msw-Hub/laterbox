package com.laterbox.job;

import com.laterbox.support.IntegrationTestSupport;
import com.laterbox.user.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 저장·작업 큐 스키마(Task 033)의 제약. 코드가 실수해도 DB가 막아야 하는 것만 본다.
 * 막는 사고: 한 글에 수집 작업이 두 개 돌아 결과가 겹치는 것, 소유자 없는 실행 중 작업, PRD 4.2에 없는 글 상태.
 */
class SaveQueueSchemaIntegrationTest extends IntegrationTestSupport {

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    UserRepository userRepository;

    @Test
    void 같은_글에_살아_있는_같은_종류_작업은_하나뿐이고_끝난_뒤에는_새로_만들_수_있다() {
        // given: 글 하나와 대기 중인 수집 작업
        long articleId = insertArticle("PENDING", "WAITING");
        long first = insertJob(articleId, "EXTRACT", "PENDING");

        // when, then: 대기·실행 중인 수집 작업이 있으면 하나 더 넣을 수 없다
        assertThatThrownBy(() -> insertJob(articleId, "EXTRACT", "PENDING"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_jobs_article_type_active");

        // when, then: 종류가 다르면(요약) 함께 있을 수 있고, 앞 작업이 끝나면 새 수집 작업을 넣을 수 있다
        assertThatCode(() -> insertJob(articleId, "SUMMARIZE", "PENDING")).doesNotThrowAnyException();
        jdbcClient.sql("UPDATE jobs SET status = 'COMPLETED' WHERE id = :id").param("id", first).update();
        assertThatCode(() -> insertJob(articleId, "EXTRACT", "PENDING")).doesNotThrowAnyException();
    }

    @Test
    void 소유자_없는_실행_중_작업과_PRD에_없는_글_상태_조합은_저장되지_않는다() {
        long articleId = insertArticle("PENDING", "WAITING");

        // 실행 중인데 워커·번호표·점유 만료 시각이 없다
        assertThatThrownBy(() -> insertJob(articleId, "EXTRACT", "PROCESSING"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_jobs_processing_owner");

        // 수집 대기인데 요약은 끝났다
        assertThatThrownBy(() -> insertArticle("PENDING", "COMPLETED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_articles_status_pair");
    }

    private long insertArticle(String extractStatus, String summaryStatus) {
        Long userId = userRepository.findByUsername(ADMIN_USERNAME).orElseThrow().getId();
        String url = "https://example.com/" + UUID.randomUUID();
        return jdbcClient.sql("""
                        INSERT INTO articles (user_id, original_url, normalized_url, source, extract_status, summary_status,
                                              fallback_type, is_read, created_at, updated_at)
                        VALUES (:userId, :url, :url, 'example.com', :extract, :summary, 'NONE', false, :now, :now)
                        RETURNING id
                        """)
                .param("userId", userId)
                .param("url", url)
                .param("extract", extractStatus)
                .param("summary", summaryStatus)
                .param("now", OffsetDateTime.now())
                .query(Long.class)
                .single();
    }

    private long insertJob(long articleId, String jobType, String status) {
        return jdbcClient.sql("""
                        INSERT INTO jobs (article_id, job_type, status, run_mode, attempt_count, next_retry_at,
                                          created_at, updated_at)
                        VALUES (:articleId, :type, :status, 'AUTO', 0, :now, :now, :now)
                        RETURNING id
                        """)
                .param("articleId", articleId)
                .param("type", jobType)
                .param("status", status)
                .param("now", OffsetDateTime.now())
                .query(Long.class)
                .single();
    }
}
