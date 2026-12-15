package com.laterbox.global.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 요청을 보낸 사람의 IP를 정한다. 로그인 실패 제한과 가입 횟수 제한이 함께 쓴다(PRD SEC-02, SEC-10).
 * CF-Connecting-IP는 누구나 꾸며 보낼 수 있으므로, 설정한 출발지(cloudflared)에서 온 요청일 때만 믿는다.
 * 예: 출발지가 cloudflared 주소이고 헤더가 203.0.113.7 → 203.0.113.7 / 출발지가 다른 곳 → 출발지 주소
 */
@Component
@EnableConfigurationProperties(ClientIpProperties.class)
public class ClientIpResolver {

    private static final String CF_CONNECTING_IP = "CF-Connecting-IP";

    private final Set<String> trustedProxies;

    public ClientIpResolver(ClientIpProperties properties) {
        this.trustedProxies = Set.copyOf(properties.trustedProxies());
    }

    /**
     * 요청의 클라이언트 IP를 돌려준다.
     */
    public String resolve(HttpServletRequest request) {
        // 1. 믿는 출발지가 아니면 헤더를 보지 않고 출발지 주소를 쓴다
        String remoteAddress = request.getRemoteAddr();
        if (!trustedProxies.contains(remoteAddress)) {
            return remoteAddress;
        }

        // 2. 믿는 출발지인데 헤더가 없으면 출발지 주소를 쓴다
        String header = request.getHeader(CF_CONNECTING_IP);
        if (header == null || header.isBlank()) {
            return remoteAddress;
        }

        // 3. Cloudflare가 적어 준 실제 클라이언트 IP를 쓴다
        return header.trim();
    }
}
