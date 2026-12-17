package com.laterbox.global.security;

import java.io.IOException;

/**
 * 요청 본문이 상한을 넘었을 때 본문을 읽는 도중 던지는 예외. 본문 조각은 담지 않는다(SEC-08).
 */
public class RequestBodyTooLargeException extends IOException {

    public RequestBodyTooLargeException(long maxBytes) {
        super("요청 본문이 상한을 넘음: " + maxBytes + "바이트");
    }
}
