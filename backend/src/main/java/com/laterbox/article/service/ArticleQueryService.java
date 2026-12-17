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

import java.util.List;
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

    private final ArticleRepository articleRepository;
    private final ArticleListRepository articleListRepository;
    private final ArticleContentRepository articleContentRepository;
    private final ArticleSummaryRepository articleSummaryRepository;

    /**
     * 로그인한 사용자의 글 목록 한 페이지(PRD FR-06, FR-08, 6.2, Task 060·062). 조건에 사용자 ID를 넣고 삭제한 글은 뺀다.
     * keyword는 제목·출처 검색어이며 없거나 공백뿐이면 전체를 본다. readStatus는 읽음 필터이고 검색과 함께 걸린다.
     */
    public ArticleListResponse findMyArticles(Long userId, String keyword, ReadStatus readStatus, int page, int size) {
        // 1. 검색어를 다듬고 길이를 확인한 뒤 LIKE 무늬로 바꾼다
        String pattern = toPattern(keyword);

        // 2. 한 페이지를 가져온다. offset은 long으로 계산해 큰 page에서 넘치지 않게 한다
        long offset = (long) page * size;
        List<ArticleSummaryResponse> items = articleListRepository.findPage(userId, pattern, readStatus, size, offset);

        // 3. 전체 개수를 센다. 검색이나 읽음 필터를 걸었을 때만 조건에 맞는 개수를 따로 센다
        long unfilteredTotal = articleListRepository.count(userId, null, ReadStatus.ALL);
        long total = unfilteredTotal;
        if (pattern != null || readStatus != ReadStatus.ALL) {
            total = articleListRepository.count(userId, pattern, readStatus);
        }
        return ArticleListResponse.of(items, page, size, total, unfilteredTotal);
    }

    // 검색어를 LIKE 무늬로 바꾼다. 검색하지 않으면 null이다. 길이는 앞뒤 공백을 지운 뒤 잰다(D4)
    private String toPattern(String keyword) {
        String normalized = SearchKeyword.normalize(keyword);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() > MAX_KEYWORD_LENGTH) {
            throw invalidKeyword("검색어는 100자 이하로 입력해 주세요.");
        }
        // PostgreSQL은 NUL 글자를 담지 못해 그대로 넘기면 500이 된다
        if (normalized.indexOf('\u0000') >= 0) {
            throw invalidKeyword("검색어에 사용할 수 없는 문자가 있습니다.");
        }
        return SearchKeyword.toLikePattern(normalized);
    }

    private FieldBusinessException invalidKeyword(String message) {
        return new FieldBusinessException(ErrorCode.VALIDATION_ERROR, "검색어 검증 실패",
                new FieldErrorDetail("q", message));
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
