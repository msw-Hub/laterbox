package com.laterbox.job.service;

import com.laterbox.job.domain.repository.JobPurgeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 글을 완전히 지울 때의 작업 정리(PRD 6.4, Task 114). article 쪽이 job을 부르는 한 방향이다(backend.md 2절).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class JobPurgeService {

    private final JobPurgeRepository jobPurgeRepository;

    /** 넘겨받은 글 가운데 실행 중인 작업이 있는 글의 ID를 돌려준다. */
    public List<Long> findArticleIdsInProcessing(List<Long> articleIds) {
        return jobPurgeRepository.findArticleIdsInProcessing(articleIds);
    }

    /** 글들의 작업 기록을 모두 지우고 건수를 돌려준다. 글을 완전히 지우는 트랜잭션에서 불린다. */
    @Transactional
    public int deleteByArticlePurge(List<Long> articleIds) {
        return jobPurgeRepository.deleteOfArticles(articleIds);
    }
}
