package com.laterbox.management.controller;

import com.laterbox.global.common.CommonResponse;
import com.laterbox.job.service.JobStatusService;
import com.laterbox.management.dto.response.JobStatusResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리 포트의 작업 큐 관측 API(docs/API.md 4장 20번, PRD 7.3, SEC-06).
 */
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class AdminStatusController {

    private final JobStatusService jobStatusService;

    /** 작업 큐 상태를 돌려준다. */
    @GetMapping("/jobs/status")
    public CommonResponse<JobStatusResponse> jobStatus() {
        return CommonResponse.of(JobStatusResponse.from(jobStatusService.read()));
    }

    // 관리 포트 골격 확인용이던 GET /internal/ping(Task 027)은 작업 큐 상태 조회가 대신해 등록하지 않는다
    // @GetMapping("/ping")
    // public CommonResponse<Map<String, String>> ping() {
    //     return CommonResponse.of(Map.of("status", "OK"));
    // }
}
