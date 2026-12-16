package com.laterbox.article.domain.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;

/**
 * 본문 수집 결과를 글에 반영하는 SQL. 결과 반영 트랜잭션 안에서 불린다(PRD 4.3).
 */
@Repository
@RequiredArgsConstructor
public class ArticleExtractRepository {

    private final JdbcClient jdbcClient;

    /**
     * 제목·작성자를 저장하고 수집 완료·요약 대기로 바꾼다. 정제 본문과 대체 요약은 Task 056·057에서 이어 저장한다.
     * 삭제된 글은 건드리지 않으며, 바꾼 건수를 돌려준다.
     */
    public int markExtracted(Long articleId, String title, String author, Instant now) {
        return jdbcClient.sql("""
                        UPDATE articles SET title = :title, author = :author, extract_status = 'COMPLETED',
                                            summary_status = 'PENDING', updated_at = :now
                         WHERE id = :id AND deleted_at IS NULL
                        """)
                .param("title", title)
                .param("author", author)
                .param("now", Timestamp.from(now))
                .param("id", articleId)
                .update();
    }
}
