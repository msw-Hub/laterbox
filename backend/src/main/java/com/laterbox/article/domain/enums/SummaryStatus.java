package com.laterbox.article.domain.enums;

/**
 * AI 요약 상태 (PRD 4.2, docs/API.md 5.1). WAITING은 본문 수집이 끝나기를 기다리는 상태다.
 */
public enum SummaryStatus {
    WAITING, PENDING, PROCESSING, COMPLETED, FAILED, NOT_AVAILABLE
}
