package com.laterbox.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * 통합 테스트의 공통 부모. 같은 설정을 쓰는 테스트가 스프링 컨텍스트와 DB 컨테이너를 함께 쓰게 해 느려지지 않게 한다.
 * 테스트마다 @MockitoBean 등을 따로 붙이지 않는다(testing.md 4절).
 */
// 관리자 계정 설정은 모든 통합 테스트가 같은 값을 써야 컨텍스트가 하나로 유지된다
@SpringBootTest(properties = {
        "laterbox.admin.username=" + IntegrationTestSupport.ADMIN_USERNAME,
        "laterbox.admin.password=" + IntegrationTestSupport.ADMIN_PASSWORD,
        "laterbox.admin.name=관리자"
})
@Import(TestcontainersConfig.class)
public abstract class IntegrationTestSupport {

    public static final String ADMIN_USERNAME = "owner";            // 테스트용 관리자 아이디
    public static final String ADMIN_PASSWORD = "test-admin-pass-1"; // 테스트용 관리자 비밀번호
}
