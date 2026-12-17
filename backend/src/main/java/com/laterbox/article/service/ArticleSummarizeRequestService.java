package com.laterbox.article.service;

import com.laterbox.article.domain.enums.ExtractStatus;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.job.dto.ManualRunResult;
import com.laterbox.job.service.ManualSummaryJobService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * 관리자의 수동 AI 요약 실행(PRD 4.3, FR-05, Task 070). 글 잠금, 작업 예약, 글 상태 변경이 한 트랜잭션이다.
 * AI는 여기서 부르지 않는다. 워커가 예약된 작업을 가져가 실행한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleSummarizeRequestService {

    private final ArticleSummaryRepository articleSummaryRepository;
    private final ManualSummaryJobService manualSummaryJobService;
    private final Clock clock;

    /**
     * 글의 요약을 시간대와 상관없이 실행하도록 예약한다.
     * 예: 요약이 끝난 글 15 → 새 수동 작업(PENDING), 이미 요약 중인 글 → 그 작업(PROCESSING)을 그대로 돌려준다.
     */
    @Transactional
    public ManualRunResult request(Long articleId) {
        Instant now = clock.instant();

        // 1. 글 행을 먼저 잠근다(글 → 작업 순서, 삭제와 같다). 없거나 삭제한 글은 404다
        Optional<ExtractStatus> extractStatus = articleSummaryRepository.lockExtractStatus(articleId);
        if (extractStatus.isEmpty()) {
            throw new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "수동 요약 대상 없음: articleId=" + articleId);
        }

        // 2. 본문 수집이 끝난 글만 요약한다. 직접 넣어 수집 완료가 된 글도 된다
        if (extractStatus.get() != ExtractStatus.COMPLETED) {
            throw new BusinessException(ErrorCode.ARTICLE_NOT_SUMMARIZABLE,
                    "수집이 끝나지 않은 글의 수동 요약: articleId=" + articleId + ", extract=" + extractStatus.get());
        }

        // 3. 작업을 예약한다
        ManualRunResult result = manualSummaryJobService.reserve(articleId, now);

        // 4. 예약했으면 글을 AI 요약 대기로 맞춘다. 실행 중이면 아무것도 바꾸지 않는다
        if ("PENDING".equals(result.status())) {
            articleSummaryRepository.markSummaryWaiting(articleId, now);
        }
        log.info("수동 요약 요청: articleId={}, jobId={}, status={}, paused={}",
                articleId, result.jobId(), result.status(), result.paused());
        return result;
    }
}
