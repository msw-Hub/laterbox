package com.laterbox.global.security;

import org.apache.coyote.AbstractProtocol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.InetAddress;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 관리 포트가 정한 주소에서만 연결을 받지 않아, 공개 연결망(cloudflared 쪽)에서도 8081에 닿는 사고를 막는다(SEC-06, Task 081).
 */
class AdminPortConfigTest {

    private final AdminPortConfig config = new AdminPortConfig();

    @ParameterizedTest
    @CsvSource(value = {
            "NULL,             NULL",          // 설정이 없으면 모든 주소(개발 PC·테스트)
            "'',               NULL",          // 비어 있어도 모든 주소
            "'   ',            NULL",          // 공백뿐이어도 모든 주소
            "' 172.30.20.2 ', 172.30.20.2"     // 앞뒤 공백을 지우고 그 주소에서만 받는다. secret-scan:allow Docker 내부 주소
    }, nullValues = "NULL")
    void 주소를_정하면_그_주소에서만_받고_비우면_모든_주소에서_받는다(String address, String expected) throws Exception {
        // given
        AdminPortProperties properties = new AdminPortProperties(0, address, Duration.ofMinutes(30), List.of());

        // when
        AdminPort adminPort = config.adminPort(properties);

        // then
        InetAddress bound = ((AbstractProtocol<?>) adminPort.connector().getProtocolHandler()).getAddress();
        if (expected == null) {
            assertThat(bound).isNull();
        } else {
            assertThat(bound).isEqualTo(InetAddress.getByName(expected));
        }
    }

    @Test
    void 해석할_수_없는_주소면_서버를_띄우지_않는다() {
        // given: 콜론이 있어 IPv6로 읽히지만 형식이 틀린 값(이름 조회 없이 바로 실패한다)
        AdminPortProperties properties = new AdminPortProperties(0, "1:2:3:4:5:6:7:8:9", Duration.ofMinutes(30), List.of());

        // when, then
        assertThatThrownBy(() -> config.adminPort(properties))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("관리 포트 주소");
    }
}
