package com.laterbox.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 통합 테스트의 공통 부모. 같은 설정을 쓰는 테스트가 스프링 컨텍스트와 DB 컨테이너를 함께 쓰게 해 느려지지 않게 한다.
 * 테스트마다 @MockitoBean 등을 따로 붙이지 않는다(testing.md 4절).
 */
// 관리자 계정 설정은 모든 통합 테스트가 같은 값을 써야 컨텍스트가 하나로 유지된다.
// 실제 포트로 확인할 테스트(/error 처리)가 있어 처음부터 실제 포트로 띄우고, MockMvc도 같은 컨텍스트에서 쓴다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "laterbox.admin.username=" + IntegrationTestSupport.ADMIN_USERNAME,
        "laterbox.admin.password=" + IntegrationTestSupport.ADMIN_PASSWORD,
        "laterbox.admin.name=관리자",
        "laterbox.scheduling.enabled=false", // 정해진 시각 작업은 끄고 테스트에서 직접 부른다
        "laterbox.batch-window.start=00:00", // 요약 테스트가 실행 시각에 좌우되지 않게 일괄 처리 시간대를 하루 전체로 둔다
        "laterbox.batch-window.end=23:59:59.999999999",
        "logging.level.com.laterbox.global.error=debug", // 401 로그(debug)까지 출력해 로그 가리기를 확인한다(Task 028)
        "laterbox.signup-limit.max-pending=100000", // 여러 테스트가 승인 대기 회원을 만들므로 상한은 서비스를 직접 만든 테스트에서만 본다
        "laterbox.admin-port.port=0" // 관리 포트도 빈 번호를 아무거나 쓴다. 실제 번호는 AdminPort 빈에서 읽는다
})
@AutoConfigureMockMvc
@Import({TestcontainersConfig.class, TestClockConfig.class})
public abstract class IntegrationTestSupport {

    public static final String ADMIN_USERNAME = "owner";            // 테스트용 관리자 아이디
    public static final String ADMIN_PASSWORD = "test-admin-pass-1"; // 테스트용 관리자 비밀번호

    @Autowired
    private JdbcClient supportJdbcClient;

    // 테스트들이 DB와 시계를 함께 쓰므로, 앞 테스트가 연 회로 차단이 다음 테스트의 요약 가져오기를 막지 않게 비운다
    @BeforeEach
    void closeCircuitBreakers() {
        supportJdbcClient.sql("DELETE FROM circuit_breakers").update();
    }
}
