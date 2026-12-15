package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.entity.Article;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 글 저장소. 조회 조건에 항상 사용자 ID를 넣는다(SEC-07).
 */
public interface ArticleRepository extends JpaRepository<Article, Long> {

    /** 그 사용자의 삭제되지 않은 글 하나를 찾는다. 남의 글이면 없는 것과 같다. */
    Optional<Article> findByIdAndUserIdAndDeletedAtIsNull(Long id, Long userId);
}
