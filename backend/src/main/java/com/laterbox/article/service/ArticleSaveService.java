package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleSaveRepository;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.article.domain.rule.SaveUrlValidator;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import com.laterbox.global.config.DailySaveLimitProperties;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.DailyLimitExceededException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/**
 * URL 저장(FR-02, PRD 6.2, Task 036). 글·카운터·작업을 한 트랜잭션으로 처리해, 한도에 걸리면 글도 남지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleSaveService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul"); // 하루 한도의 날짜 기준

    private final ArticleSaveRepository articleSaveRepository;
    private final ArticleSummaryRepository articleSummaryRepository;
    private final DailySaveLimitProperties dailySaveLimitProperties;
    private final Clock clock;

    /** 저장 결과. created가 true면 새 글(202), false면 이미 있던 글(200)이다. */
    public record SaveResult(ArticleSummaryResponse article, boolean created) {
    }

    /**
     * 주소를 저장한다. 같은 주소가 이미 있으면 그 글을 돌려주고 한도를 쓰지 않는다.
     */
    @Transactional
    public SaveResult save(LoginUser loginUser, String url) {
        // 1. 주소를 검사하고 정규화한다. 걸리면 400이다
        SaveUrlValidator.ValidUrl validUrl = SaveUrlValidator.validate(url);
        Instant now = clock.instant();

        // 2. 새 글로 넣어 본다. 같은 주소가 있으면 넣지 않고 기존 글을 돌려준다(한도·작업 없음)
        Optional<ArticleSummaryResponse> inserted = articleSaveRepository.insertIfAbsent(
                loginUser.userId(), url.strip(), validUrl.normalizedUrl(), validUrl.source(), now);
        if (inserted.isEmpty()) {
            ArticleSummaryResponse existing = articleSaveRepository
                    .findActive(loginUser.userId(), validUrl.normalizedUrl())
                    .orElseThrow(() -> new BusinessException(ErrorCode.INTERNAL_SERVER_ERROR,
                            "중복으로 넣지 못한 글을 다시 찾지 못함"));
            // 요약이 끝난 글은 태그도 함께 돌려준다(docs/API.md 3.2의 7번)
            if (existing.hasAiSummary()) {
                existing = existing.withTags(articleSummaryRepository.findTagNames(existing.id()));
            }
            return new SaveResult(existing, false);
        }
        ArticleSummaryResponse article = inserted.get();

        // 3. 새 글이면 오늘 카운터를 올린다. 한도에 닿았으면 예외로 트랜잭션을 되돌려 글도 남기지 않는다
        Integer limit = dailySaveLimitProperties.limitOf(loginUser.role());
        if (limit == null) {
            throw new BusinessException(ErrorCode.DEMO_READ_ONLY, "한도가 없는 역할의 저장 시도");
        }
        LocalDate today = LocalDate.ofInstant(now, SEOUL);
        if (articleSaveRepository.increaseDailyCount(loginUser.userId(), today, limit) == 0) {
            log.warn("하루 저장 한도 초과: userId={}, limit={}", loginUser.userId(), limit);
            throw new DailyLimitExceededException(limit, "하루 저장 한도 초과");
        }

        // 4. 본문 수집 작업을 넣는다. 커밋되면 워커가 가져간다
        articleSaveRepository.insertExtractJob(article.id(), now);
        log.info("글 저장: userId={}, articleId={}", loginUser.userId(), article.id());
        return new SaveResult(article, true);
    }
}
