package com.laterbox.article.domain.entity;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.enums.FallbackType;
import com.laterbox.article.domain.enums.SummaryStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 사용자가 저장한 글. 사용자는 연관관계 없이 ID만 가진다(backend.md 3절).
 */
@Entity
@Table(name = "articles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Article {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;          // 글을 저장한 사용자

    private String originalUrl;   // 입력한 주소

    private String normalizedUrl; // 중복 판정용 주소

    private String source;        // 출처 호스트

    private String title;         // 수집 전에는 없음

    private String author;        // 없을 수 있음

    @Enumerated(EnumType.STRING)
    private ExtractStatus extractStatus;

    @Enumerated(EnumType.STRING)
    private SummaryStatus summaryStatus;

    @Enumerated(EnumType.STRING)
    private FallbackType fallbackType;

    private boolean isRead;

    private Instant deletedAt;    // 삭제 시각. 삭제되지 않았으면 null

    @Column(updatable = false)
    private Instant createdAt;    // 저장일

    private Instant updatedAt;

    /**
     * 막 저장한 글을 만든다. 본문 수집 전이므로 수집 대기, 요약은 수집을 기다린다(PRD 4.2).
     */
    public static Article create(Long userId, String originalUrl, String normalizedUrl, String source, Instant now) {
        Article article = new Article();
        article.userId = userId;
        article.originalUrl = originalUrl;
        article.normalizedUrl = normalizedUrl;
        article.source = source;
        article.extractStatus = ExtractStatus.PENDING;
        article.summaryStatus = SummaryStatus.WAITING;
        article.fallbackType = FallbackType.NONE;
        article.isRead = false;
        article.createdAt = now;
        article.updatedAt = now;
        return article;
    }
}
