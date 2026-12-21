package com.laterbox.article.service;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.entity.ArticleContent;
import com.laterbox.article.domain.enums.ReadStatus;
import com.laterbox.article.domain.enums.SummaryStatus;
import com.laterbox.article.domain.repository.ArticleContentRepository;
import com.laterbox.article.domain.repository.ArticleListRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.domain.repository.ArticleSummaryRepository;
import com.laterbox.article.domain.rule.SearchKeyword;
import com.laterbox.article.dto.response.ArticleDetailResponse;
import com.laterbox.article.dto.response.ArticleListResponse;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.error.FieldBusinessException;
import com.laterbox.global.error.FieldErrorDetail;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 글 조회. 다른 사용자의 글은 없는 글과 같은 404로 답한다(SEC-07).
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleQueryService {

    private static final int MAX_KEYWORD_LENGTH = 100; // PRD 6.2
    private static final int MAX_TAG_LENGTH = 30;      // PRD 6.3, article_tags.name 길이(글자 수)

    private final ArticleRepository articleRepository;
    private final ArticleListRepository articleListRepository;
    private final ArticleContentRepository articleContentRepository;
    private final ArticleSummaryRepository articleSummaryRepository;

    /**
     * 로그인한 사용자의 글 목록 한 페이지(PRD FR-06, FR-08, 6.2, Task 060·062). 조건에 사용자 ID를 넣고 삭제한 글은 뺀다.
     * keyword는 제목·출처 검색어, tag는 대소문자를 구분하지 않고 일치시키는 AI 태그 하나이며 없거나 공백뿐이면 거르지 않는다.
     * readStatus는 읽음 필터이고 세 조건은 모두 함께 걸린다.
     */
    public ArticleListResponse findMyArticles(Long userId, String keyword, ReadStatus readStatus, String tag,
                                              int page, int size) {
        // 1. 검색어와 태그를 다듬고 확인한다. 검색어는 LIKE 무늬로 바꾼다
        String pattern = toPattern(keyword);
        String tagName = toTagName(tag);

        // 2. 한 페이지를 가져온다. offset은 long으로 계산해 큰 page에서 넘치지 않게 한다
        long offset = (long) page * size;
        List<ArticleSummaryResponse> items =
                articleListRepository.findPage(userId, pattern, readStatus, tagName, size, offset);

        // 3. 그 페이지의 AI 요약 글에 태그를 채운다
        items = attachTags(items);

        // 4. 전체 개수를 센다. 조건을 하나라도 걸었을 때만 조건에 맞는 개수를 따로 센다
        long unfilteredTotal = articleListRepository.count(userId, null, ReadStatus.ALL, null);
        long total = unfilteredTotal;
        if (pattern != null || readStatus != ReadStatus.ALL || tagName != null) {
            total = articleListRepository.count(userId, pattern, readStatus, tagName);
        }
        return ArticleListResponse.of(items, page, size, total, unfilteredTotal);
    }

    // 페이지의 글 ID를 모아 태그를 한 번의 조회로 읽는다(글마다 조회하지 않는다)
    private List<ArticleSummaryResponse> attachTags(List<ArticleSummaryResponse> items) {
        // 1. AI 요약 글만 태그가 있다. 다시 요약을 기다리는 글에 남은 옛 태그는 읽지 않는다
        List<Long> summarizedIds = new ArrayList<>();
        for (ArticleSummaryResponse item : items) {
            if (item.hasAiSummary()) {
                summarizedIds.add(item.id());
            }
        }
        if (summarizedIds.isEmpty()) {
            return items;
        }

        // 2. 한 번에 읽어 글마다 나눠 담는다. 순서는 목록 순서 그대로다
        Map<Long, List<String>> tagsByArticle = articleSummaryRepository.findTagNamesByArticleIds(summarizedIds);
        List<ArticleSummaryResponse> result = new ArrayList<>();
        for (ArticleSummaryResponse item : items) {
            result.add(item.withTags(tagsByArticle.getOrDefault(item.id(), List.of())));
        }
        return result;
    }

    // 검색어를 LIKE 무늬로 바꾼다. 검색하지 않으면 null이다. 길이는 앞뒤 공백을 지운 뒤 잰다(D4)
    private String toPattern(String keyword) {
        String normalized = SearchKeyword.normalize(keyword);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() > MAX_KEYWORD_LENGTH) {
            throw invalidInput("q", "검색어는 100자 이하로 입력해 주세요.");
        }
        // PostgreSQL은 NUL 글자를 담지 못해 그대로 넘기면 500이 된다
        if (normalized.indexOf('\u0000') >= 0) {
            throw invalidInput("q", "검색어에 사용할 수 없는 문자가 있습니다.");
        }
        return SearchKeyword.toLikePattern(normalized);
    }

    // 태그를 검색어와 같은 방식으로 다듬는다. 거르지 않으면 null이다.
    // 길이는 저장할 때(SummaryAnswer)와 같이 코드 포인트로 센다. 그래야 저장된 태그는 모두 거를 수 있다
    private String toTagName(String tag) {
        String normalized = SearchKeyword.normalize(tag);
        if (normalized == null) {
            return null;
        }
        if (normalized.codePointCount(0, normalized.length()) > MAX_TAG_LENGTH) {
            throw invalidInput("tag", "태그는 30자 이하로 입력해 주세요.");
        }
        if (normalized.indexOf('\u0000') >= 0) {
            throw invalidInput("tag", "태그에 사용할 수 없는 문자가 있습니다.");
        }
        return normalized;
    }

    private FieldBusinessException invalidInput(String field, String message) {
        return new FieldBusinessException(ErrorCode.VALIDATION_ERROR, "목록 조건 검증 실패: " + field,
                new FieldErrorDetail(field, message));
    }

    /**
     * 로그인한 사용자의 글 하나를 돌려준다. 먼저 찾고 주인을 비교하지 않고, 조회 조건에 사용자 ID를 넣는다(backend.md 3절).
     */
    public ArticleDetailResponse findMyArticle(Long userId, Long articleId) {
        Optional<Article> found = articleRepository.findByIdAndUserIdAndDeletedAtIsNull(articleId, userId);
        if (found.isEmpty()) {
            throw new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "없거나 다른 사용자의 글");
        }
        // 주인 확인을 마친 뒤 본문을 읽는다. 수집 전에는 행이 없다
        Optional<ArticleContent> content = articleContentRepository.findById(articleId);

        // AI 요약과 태그는 요약이 끝난 글에서만 읽는다. 다시 요약을 기다리는 동안 남은 옛 값은 보여 주지 않는다
        ArticleSummaryRepository.StoredSummary summary = null;
        List<String> tags = List.of();
        if (found.get().getSummaryStatus() == SummaryStatus.COMPLETED) {
            summary = articleSummaryRepository.findSummary(articleId).orElse(null);
            if (summary == null) {
                // 상태를 읽은 직후 본문 직접 넣기가 요약을 지운 순간이다. 대체 요약으로 답한다
                log.warn("요약 완료 상태인데 요약이 없음: articleId={}", articleId);
            } else {
                tags = articleSummaryRepository.findTagNames(articleId);
            }
        }
        return ArticleDetailResponse.from(found.get(), content.orElse(null), summary, tags);
    }
}
