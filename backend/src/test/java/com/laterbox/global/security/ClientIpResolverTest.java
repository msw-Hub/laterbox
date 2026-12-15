package com.laterbox.global.security;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 아무나 CF-Connecting-IP를 꾸며 보내 IP 제한을 피하거나 남의 IP를 막는 사고를 막는다(SEC-02).
 */
class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver(new ClientIpProperties(List.of("192.0.2.10")));

    @ParameterizedTest
    @CsvSource({
            "192.0.2.10, 203.0.113.7, 203.0.113.7", // cloudflared에서 왔으면 헤더를 믿는다
            "198.51.100.50,203.0.113.7, 198.51.100.50",  // 다른 출발지의 헤더는 무시한다
            "192.0.2.10,  '',          192.0.2.10"  // 헤더가 없으면 출발지 주소
    })
    void cloudflared에서_온_요청일_때만_CF_Connecting_IP를_믿는다(String remote, String header, String expected) {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remote);
        if (!header.isEmpty()) {
            request.addHeader("CF-Connecting-IP", header);
        }

        // when
        String clientIp = resolver.resolve(request);

        // then
        assertThat(clientIp).isEqualTo(expected);
    }
}
