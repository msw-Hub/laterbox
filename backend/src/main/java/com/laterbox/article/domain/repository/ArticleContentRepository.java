package com.laterbox.article.domain.repository;

import com.laterbox.article.domain.entity.ArticleContent;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 본문 저장소. 주인 확인을 마친 글의 ID로만 부른다(SEC-07).
 * 삭제는 본문 행을 지우지 않으므로 ID만으로 조회해야 앞의 글 조회와 어긋나지 않는다.
 */
public interface ArticleContentRepository extends JpaRepository<ArticleContent, Long> {
}
