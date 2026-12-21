package com.laterbox.infra.http;

import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.EventListener;
import okhttp3.Protocol;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;

/**
 * 실제로 연결한 IP를 로그로 남긴다(PRD 5.2 SSRF-11). DNS가 무엇을 돌려줬든 서버가 어디에 연결했는지가 사후 확인의 근거다.
 * 로그의 URL은 쿼리스트링을 빼고 호스트만 남긴다(SEC-08).
 */
@Slf4j
class ConnectionLogListener extends EventListener {

    @Override
    public void connectStart(Call call, InetSocketAddress address, Proxy proxy) {
        log.info("외부 연결 시작 host={} address={} port={}", call.request().url().host(),
                address.getAddress().getHostAddress(), address.getPort());
    }

    @Override
    public void connectFailed(Call call, InetSocketAddress address, Proxy proxy, Protocol protocol, IOException e) {
        log.warn("외부 연결 실패 host={} address={} 이유={}", call.request().url().host(),
                address.getAddress().getHostAddress(), e.getClass().getSimpleName());
    }
}
