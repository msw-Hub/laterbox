package com.laterbox.article.controller;

import com.laterbox.article.dto.request.SaveArticleRequest;
import com.laterbox.article.dto.response.ArticleSummaryResponse;
import com.laterbox.article.service.ArticleSaveService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import com.laterbox.article.dto.response.ArticleDetailResponse;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * 글 API (docs/API.md 3.2). 저장(Task 036), 단건 조회 골격, 삭제(Task 059)가 있다.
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
