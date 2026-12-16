package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleDeleteRepository;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.job.service.JobCancelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * 글 삭제(PRD FR-09, 4.4, Task 059). 글을 소프트 삭제하고 대기 중인 작업을 한 트랜잭션에서 취소한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleDeleteService {

    private final ArticleDeleteRepository articleDeleteRepository;
    private final JobCancelService jobCancelService;
    private final Clock clock;

    /**
     * 로그인한 사용자의 글 하나를 지운다. 사용자 ID는 세션에서 얻은 값이다.
     * 예: 사용자 7이 글 42를 지우면 글 42에 삭제 시각이 찍히고 글 42의 대기 작업이 취소된다. 글 43이 남의 글이면 404다.
     */
    @Transactional
    public void delete(Long userId, Long articleId) {
        Instant now = clock.instant();

        // 1. 조건에 사용자 ID를 넣어 삭제 시각을 찍는다. 0건이면 남의 글·없는 글·이미 지운 글이고 모두 같은 404다(SEC-07)
        int deleted = articleDeleteRepository.softDelete(articleId, userId, now);
        if (deleted == 0) {
            throw new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "삭제 대상 없음(남의 글·없는 글·이미 지운 글)");
        }

        // 2. 같은 트랜잭션에서 대기 작업을 취소한다. 실행 중 작업은 결과 반영 때 삭제를 보고 취소된다(PRD 4.4)
        int cancelled = jobCancelService.cancelPendingByArticleDelete(articleId, now);
        log.info("글 삭제: articleId={}, cancelledJobs={}", articleId, cancelled);
    }
}
