package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.entity.Article;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/**
 * 글 저장소. 조회 조건에 항상 사용자 ID를 넣는다(SEC-07).
 */
public interface ArticleRepository extends JpaRepository<Article, Long> {

    /** 그 사용자의 삭제되지 않은 글 하나를 찾는다. 남의 글이면 없는 것과 같다. */
    Optional<Article> findByIdAndUserIdAndDeletedAtIsNull(Long id, Long userId);

    /**
     * 읽음 여부만 바꾸고 바꾼 건수를 돌려준다. 엔티티를 읽어 고치지 않는 이유: Hibernate는 모든 칸을 다시 쓰므로
     * 작업 워커가 같은 글의 추출 상태·제목을 바꾸는 것과 겹치면 옛값으로 덮어쓴다.
     */
    @Modifying
    @Query("update Article a set a.isRead = :isRead, a.updatedAt = :now "
            + "where a.id = :id and a.userId = :userId and a.deletedAt is null")
    int updateReadStatus(@Param("id") Long id, @Param("userId") Long userId, @Param("isRead") boolean isRead,
                         @Param("now") Instant now);
}
