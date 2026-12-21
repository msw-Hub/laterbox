package com.laterbox.global.common;

/**
 * 성공 응답을 감싸는 공통 래퍼. 응답 본문은 {@code {"data": ...}} 하나뿐이다(docs/API.md 1.2).
 * 본문이 없는 성공은 {@code {"data": null}}이다. null도 필드로 나가야 하므로 별도 제외 설정을 두지 않는다.
 *
 * @param data 응답 데이터 (없으면 null)
 * @param <T> 데이터 타입
 */
public record CommonResponse<T>(T data) {

    /** 데이터가 있는 성공 응답을 만든다. */
    public static <T> CommonResponse<T> of(T data) {
        return new CommonResponse<>(data);
    }

    /** 본문이 없는 성공 응답({@code {"data": null}})을 만든다. */
    public static CommonResponse<Void> empty() {
        return new CommonResponse<>(null);
    }
}
