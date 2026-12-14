package com.laterbox.global.error;

/**
 * 입력칸 하나의 오류. 오류 응답의 {@code fieldErrors} 배열 원소다(docs/API.md 1.3).
 * 사용자가 보낸 입력값은 담지 않는다(SEC-08).
 *
 * @param field 오류가 난 입력칸 이름 (예: username, items[0].name)
 * @param message 사용자에게 보여 줄 한국어 문구
 */
public record FieldErrorDetail(String field, String message) {
}
