package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticlePurgeRepository;
import com.laterbox.job.service.JobPurgeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * 지운 지 오래된 글을 DB에서 완전히 지운다(PRD 6.4, Task 114).
 * 사용자가 글을 지울 때는 삭제 시각만 찍고(ArticleDeleteService), 실제 행은 보관 기간이 지난 뒤 여기서 지운다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@EnableConfigurationProperties(ArticlePurgeProperties.class)
public class ArticlePurgeService {

    private final ArticlePurgeRepository articlePurgeRepository;
    private final JobPurgeService jobPurgeService;
    private final ArticlePurgeProperties properties;
    private final Clock clock;

    /**
     * 보관 기간이 지난 삭제 글과 딸린 행을 한 트랜잭션에서 지우고, 지운 글 수를 돌려준다.
     * 예: 보관 기간이 30일이면 31일 전에 지운 글은 사라지고, 29일 전에 지운 글과 지우지 않은 글은 남는다.
     */
    @Transactional
    @Scheduled(cron = "${laterbox.article-purge.cron}", zone = "Asia/Seoul")
    public int purgeExpired() {
        // 1. 보관 기간이 지난 글을 잠그고 고른다
        Instant cutoff = clock.instant().minus(properties.retention());
        List<Long> articleIds = articlePurgeRepository.lockExpired(cutoff, properties.batchSize());

        // 2. 실행 중인 작업이 있는 글은 뺀다. 작업이 끝나거나 복구된 뒤 다음 실행에서 지운다
        if (!articleIds.isEmpty()) {
            articleIds.removeAll(jobPurgeService.findArticleIdsInProcessing(articleIds));
        }
        if (articleIds.isEmpty()) {
            log.info("완전히 지울 글이 없습니다");
            return 0;
        }

        // 3. 글을 가리키는 행(작업, 본문, 요약, 태그)을 먼저 지운다. 남아 있으면 외래 키가 글 삭제를 막는다
        int jobs = jobPurgeService.deleteByArticlePurge(articleIds);
        articlePurgeRepository.deleteChildren(articleIds);

        // 4. 글을 지운다
        int deleted = articlePurgeRepository.deleteArticles(articleIds);
        log.info("보관 기간이 지난 삭제 글을 완전히 지웠습니다: articles={}, jobs={}", deleted, jobs);
        return deleted;
    }
}
