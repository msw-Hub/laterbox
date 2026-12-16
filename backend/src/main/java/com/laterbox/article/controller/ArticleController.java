package com.laterbox.article.controller;

import com.laterbox.article.dto.request.SaveArticleRequest;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import com.laterbox.article.service.ArticleSaveService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.laterbox.article.dto.response.ArticleDetailResponse;
import com.laterbox.article.dto.response.ArticleListResponse;
import com.laterbox.article.service.ArticleDeleteService;
import com.laterbox.article.service.ArticleQueryService;
import com.laterbox.global.common.CommonResponse;
import com.laterbox.global.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 글 API (docs/API.md 3.2). 저장(Task 036), 목록(Task 060), 단건 조회 골격, 삭제(Task 059)가 있다.
 */
@RestController
@RequestMapping("/api/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleQueryService articleQueryService;
    private final ArticleSaveService articleSaveService;
    private final ArticleDeleteService articleDeleteService;

    /** 주소를 저장한다. 새 글이면 202, 이미 저장한 주소면 기존 글과 200이다. */
    @PostMapping
    public ResponseEntity<CommonResponse<ArticleSummaryResponse>> saveArticle(
            @AuthenticationPrincipal LoginUser loginUser, @Valid @RequestBody SaveArticleRequest request) {
        ArticleSaveService.SaveResult result = articleSaveService.save(loginUser, request.url());
        HttpStatus status = HttpStatus.OK;
        if (result.created()) {
            status = HttpStatus.ACCEPTED;
        }
        return ResponseEntity.status(status).body(CommonResponse.of(result.article()));
    }

    /**
     * 내 글 목록을 최신순으로 한 페이지씩 준다(docs/API.md 1.4, 3.2의 8번).
     * 잘못된 page·size는 400이다: 숫자가 아니면 형식 오류, 범위 밖이면 제약 위반(Spring 기본 Pageable은 조용히 고쳐서 쓰지 않는다).
     * q는 제목·출처 검색어다. @Size를 붙이지 않고 서비스에서 앞뒤 공백을 지운 뒤 길이를 잰다(지우면 100자인 값이 400이 되지 않게).
     * 아직 받지 않는 파라미터: readStatus(읽음 필터, Task 100), tag(태그 필터, Task 067). 지금은 보내도 무시된다.
     */
    @GetMapping
    public CommonResponse<ArticleListResponse> findArticles(
            @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "페이지는 0 이상이어야 합니다.") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "페이지 크기는 1에서 50 사이여야 합니다.")
            @Max(value = 50, message = "페이지 크기는 1에서 50 사이여야 합니다.") int size) {
        return CommonResponse.of(articleQueryService.findMyArticles(loginUser.userId(), q, page, size));
    }

    /** 내 글 하나를 읽는다. 사용자 ID는 세션에서만 얻는다. */
    @GetMapping("/{articleId}")
    public CommonResponse<ArticleDetailResponse> findArticle(@AuthenticationPrincipal LoginUser loginUser,
                                                             @PathVariable Long articleId) {
        return CommonResponse.of(articleQueryService.findMyArticle(loginUser.userId(), articleId));
    }

    /** 내 글 하나를 지운다(소프트 삭제). 남의 글·없는 글·이미 지운 글은 404다. */
    @DeleteMapping("/{articleId}")
    public CommonResponse<Void> deleteArticle(@AuthenticationPrincipal LoginUser loginUser,
                                              @PathVariable Long articleId) {
        articleDeleteService.delete(loginUser.userId(), articleId);
        return CommonResponse.empty();
    }
}
