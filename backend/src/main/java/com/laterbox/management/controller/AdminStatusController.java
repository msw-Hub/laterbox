package com.laterbox.management.controller;

import com.laterbox.global.common.CommonResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 관리 포트가 열리고 관리자 로그인이 동작하는지 확인하는 골격 엔드포인트(ROADMAP Task 027).
 * 작업 큐 상태 조회(docs/API.md 20)가 생기면 그쪽으로 확인하고 이것은 지운다.
 */
@RestController
@RequestMapping("/internal")
public class AdminStatusController {

    /** 관리 포트에서 로그인한 관리자에게만 응답한다. */
    @GetMapping("/ping")
    public CommonResponse<Map<String, String>> ping() {
        return CommonResponse.of(Map.of("status", "OK"));
    }
}
