package com.laterbox.article.domain.entity;

import com.laterbox.article.domain.enums.ContentSource;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 정제한 본문과 대체 요약(docs/ERD.md). 본문 수집이 끝난 글에만 행이 있다. 쓰기는 수집 결과 반영(Task 057)이 SQL로 하고,
 * 여기서는 읽기 화면이 볼 때만 쓴다. 정제는 저장 때 한 번 했으므로 읽을 때 다시 정제하지 않는다.
 */
@Entity
@Table(name = "article_contents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ArticleContent {

    @Id
    private Long articleId;          // 글 하나에 본문 하나

    private String contentHtml;      // 정제 본문(Safelist 통과분만)

    private boolean contentTruncated; // 길어서 잘렸는지

    private String fallbackSummary;  // 대체 요약(일반 텍스트). 없으면 null

    @Enumerated(EnumType.STRING)
    private ContentSource contentSource; // 자동 수집인지 직접 넣었는지
}
