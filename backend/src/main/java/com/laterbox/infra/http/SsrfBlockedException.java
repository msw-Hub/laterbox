package com.laterbox.infra.http;

import java.net.UnknownHostException;

/**
 * SSRF 방어 겹이 연결을 막았을 때 던진다(PRD 5.2). 작업 실패 유형은 {@code SSRF_BLOCKED}(즉시 실패, PRD 4.6)다.
 *
 * <p>{@code UnknownHostException}을 상속하는 이유: OkHttp {@code Dns.lookup}은 이 예외만 던지도록 선언되어 있어서, DNS 겹에서
 * 막을 때도 같은 예외 하나를 쓰기 위해서다. 부르는 쪽은 {@code UnknownHostException}(조회 실패, 재시도)보다 이 예외를 먼저 확인해야 한다.
 */
public class SsrfBlockedException extends UnknownHostException {

    public SsrfBlockedException(String message) {
        super(message);
    }
}
