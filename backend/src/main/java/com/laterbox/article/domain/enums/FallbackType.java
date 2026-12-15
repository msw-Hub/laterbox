package com.laterbox.article.domain.enums;

/**
 * 대체 요약 종류 (docs/API.md 5.1). AI는 저장하지 않고 요약 상태로 계산한다(docs/ERD.md).
 */
public enum FallbackType {
    META_DESCRIPTION, EXCERPT, NONE
}
