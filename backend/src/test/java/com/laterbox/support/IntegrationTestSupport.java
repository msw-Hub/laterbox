package com.laterbox.support;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/**
 * 통합 테스트의 공통 부모. 같은 설정을 쓰는 테스트가 스프링 컨텍스트와 DB 컨테이너를 함께 쓰게 해 느려지지 않게 한다.
 * 테스트마다 @MockitoBean 등을 따로 붙이지 않는다(testing.md 4절).
 */
@SpringBootTest
@Import(TestcontainersConfig.class)
public abstract class IntegrationTestSupport {
}
