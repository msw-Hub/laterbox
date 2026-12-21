package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.article.domain.repository.DemoSeedRepository;
import com.laterbox.article.domain.rule.ContentSanitizer;
import com.laterbox.article.domain.rule.UrlNormalizer;
import com.laterbox.article.service.model.DemoArticle;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * 데모 계정에 예시 글을 넣는다(PRD 2장 데모 데이터, ROADMAP Task 075). 실제 수집 없이 DemoArticleCatalog의 값 그대로 넣는다.
 * 이미 있는 주소는 건너뛰므로 서버를 켤 때마다 불려도 같은 글이 두 번 들어가지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@EnableConfigurationProperties(ContentProperties.class)
public class DemoArticleSeedService {

    private final DemoSeedRepository demoSeedRepository;
    private final ArticleSummaryRepository articleSummaryRepository;
    private final ContentProperties contentProperties;
    private final Clock clock;

    /**
     * 예시 글 중 아직 없는 것만 데모 사용자의 글로 넣고, 넣은 개수를 돌려준다.
     */
    @Transactional
    public int seed(Long demoUserId) {
        Instant now = Instant.now(clock);
        int inserted = 0;
        for (DemoArticle sample : DemoArticleCatalog.all()) {
            if (seedOne(demoUserId, sample, now)) {
                inserted++;
            }
        }
        // 다시 켤 때는 0개가 정상이라 넣었을 때만 남긴다
        if (inserted > 0) {
            log.info("데모 예시 글 {}개를 넣었습니다", inserted);
        }
        return inserted;
    }

    // 예시 글 하나를 넣는다. 이미 있어 건너뛰었으면 false
    private boolean seedOne(Long demoUserId, DemoArticle sample, Instant now) {
        // 1. 저장 API와 같은 규칙으로 중복 판정용 주소와 출처 호스트를 만든다
        String normalizedUrl = UrlNormalizer.normalize(sample.url());
        String source = URI.create(normalizedUrl).getHost();
        Instant savedAt = now.minus(Duration.ofDays(sample.daysAgo()));

        // 2. 글을 넣는다. 같은 주소가 이미 있으면 본문·요약도 넣지 않고 끝낸다
        Optional<Long> articleId = demoSeedRepository.insertArticleIfAbsent(demoUserId, sample.url(), normalizedUrl,
                source, sample.title(), sample.author(), sample.extractStatus().name(),
                sample.summaryStatus().name(), sample.fallbackType().name(), sample.read(), savedAt);
        if (articleId.isEmpty()) {
            return false;
        }

        // 3. 본문은 수집한 글과 같은 정제를 거쳐 넣는다. 예시 글이라도 읽기 화면이 그리는 HTML은 Safelist 통과분만 둔다(PRD 5.3)
        if (sample.contentHtml() != null) {
            ContentSanitizer.Result sanitized = ContentSanitizer.sanitizeHtml(sample.contentHtml(), sample.url(),
                    contentProperties.maxSanitizedLength());
            demoSeedRepository.insertContent(articleId.get(), sanitized.html(), sanitized.truncated(),
                    sample.fallbackSummary());
        }

        // 4. AI 요약과 태그를 넣는다. 태그 위치는 1부터다
        if (!sample.summaryLines().isEmpty()) {
            demoSeedRepository.insertSummary(articleId.get(), sample.summaryLines(), savedAt);
            List<String> tags = sample.tags();
            for (int index = 0; index < tags.size(); index++) {
                articleSummaryRepository.insertTag(articleId.get(), index + 1, tags.get(index));
            }
        }
        return true;
    }
}
