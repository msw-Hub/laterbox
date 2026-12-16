package com.laterbox.infra.http;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

import java.io.IOException;

/**
 * 모든 요청에 {@code Connection: close}를 붙인다(PRD 5.2 SSRF-07). 서버와 OkHttp 모두 연결을 다시 쓰지 않게 한다.
 * OkHttp는 이 헤더가 이미 있으면 {@code Keep-Alive}로 바꾸지 않는다.
 */
class ConnectionCloseInterceptor implements Interceptor {

    @Override
    public Response intercept(Chain chain) throws IOException {
        Request request = chain.request().newBuilder().header("Connection", "close").build();
        return chain.proceed(request);
    }
}
