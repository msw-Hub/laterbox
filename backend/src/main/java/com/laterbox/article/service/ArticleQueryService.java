package com.laterbox.article.service;

import com.laterbox.article.domain.entity.Article;
import com.laterbox.article.domain.entity.ArticleContent;
import com.laterbox.article.domain.repository.ArticleContentRepository;
import com.laterbox.article.domain.repository.ArticleListRepository;
import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.dto.response.ArticleDetailResponse;
import com.laterbox.article.dto.response.ArticleListResponse;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * 글 조회. 다른 사용자의 글은 없는 글과 같은 404로 답한다(SEC-07).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleQueryService {

    private final ArticleRepository articleRepository;
    private final ArticleListRepository articleListRepository;
    private final ArticleContentRepository articleContentRepository;

    /**
     * 로그인한 사용자의 글 목록 한 페이지(PRD FR-06, 6.2, Task 060). 조건에 사용자 ID를 넣고 삭제한 글은 뺀다.
     * 검색·필터가 아직 없어 필터 적용 개수와 전체 개수가 같다. 같은 개수 쿼리를 두 번 돌리지 않고 한 번 센 값을 함께 쓴다.
     */
    public ArticleListResponse findMyArticles(Long userId, int page, int size) {
        // 1. 한 페이지를 가져온다. offset은 long으로 계산해 큰 page에서 넘치지 않게 한다
        long offset = (long) page * size;
        List<ArticleSummaryResponse> items = articleListRepository.findPage(userId, size, offset);

        // 2. 전체 개수를 한 번 센다
        long total = articleListRepository.countActive(userId);
        return ArticleListResponse.of(items, page, size, total, total);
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
        return ArticleDetailResponse.from(found.get(), content.orElse(null));
    }
}
