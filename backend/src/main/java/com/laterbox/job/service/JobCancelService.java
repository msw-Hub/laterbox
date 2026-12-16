package com.laterbox.job.service;

import com.laterbox.job.domain.repository.JobCancelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * 글 삭제에 따른 작업 취소(PRD 4.4, Task 059). article 쪽이 job을 부르는 한 방향이다(backend.md 2절).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobCancelService {

    private final JobCancelRepository jobCancelRepository;

    /** 삭제한 글의 대기 작업을 취소하고 건수를 돌려준다. 글 삭제와 같은 트랜잭션에서 불린다. */
    @Transactional
    public int cancelPendingByArticleDelete(Long articleId, Instant now) {
        return jobCancelRepository.cancelPendingOfArticle(articleId, now);
    }
}
