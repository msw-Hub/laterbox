package com.laterbox.article.domain.enums;

/**
 * 본문이 어디서 왔는지(PRD FR-18). 값은 docs/API.md 9번 contentSource와 같다.
 */
public enum ContentSource {
    AUTO,   // 자동 수집
    MANUAL  // 사용자가 직접 넣은 본문
}
