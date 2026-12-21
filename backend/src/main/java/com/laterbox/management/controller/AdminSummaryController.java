package com.laterbox.management.controller;

import com.laterbox.article.service.ArticleSummarizeRequestService;
import com.laterbox.global.common.CommonResponse;
import com.laterbox.job.dto.ManualRunResult;
import com.laterbox.management.dto.response.ManualSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리 포트의 수동 AI 요약 실행 API(docs/API.md 4장 21번, PRD 4.3, SEC-06).
 */
@RestController
@RequestMapping("/internal/articles")
@RequiredArgsConstructor
public class AdminSummaryController {

    private final ArticleSummarizeRequestService articleSummarizeRequestService;

    /** 글의 요약을 수동 실행으로 예약한다. 예약했으면 202, 이미 실행 중이면 200이다. */
    @PostMapping("/{articleId}/summarize")
    public ResponseEntity<CommonResponse<ManualSummaryResponse>> summarize(@PathVariable Long articleId) {
        ManualRunResult result = articleSummarizeRequestService.request(articleId);
        HttpStatus status = HttpStatus.ACCEPTED;
        if ("PROCESSING".equals(result.status())) {
            status = HttpStatus.OK;
        }
        return ResponseEntity.status(status)
                .body(CommonResponse.of(ManualSummaryResponse.from(articleId, result)));
    }
}
