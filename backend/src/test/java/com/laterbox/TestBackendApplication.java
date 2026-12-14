package com.laterbox;

import com.laterbox.support.TestcontainersConfig;
import org.springframework.boot.SpringApplication;

/**
 * 개발용 실행 입구. .\gradlew.bat bootTestRun으로 실행하면 PostgreSQL 컨테이너가 함께 뜬다.
 */
public class TestBackendApplication {

    public static void main(String[] args) {
        SpringApplication.from(BackendApplication::main).with(TestcontainersConfig.class).run(args);
    }
}
