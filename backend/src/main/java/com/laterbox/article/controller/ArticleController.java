package com.laterbox.article.controller;

import com.laterbox.article.dto.response.ArticleDetailResponse;
import com.laterbox.article.service.ArticleQueryService;
import com.laterbox.global.common.CommonResponse;
import com.laterbox.global.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 글 API (docs/API.md 3.2). 1단계는 단건 조회 골격만 있다.
 */
@RestController
@RequestMapping("/api/articles")
@RequiredArgsConstructor
public class ArticleController {

    private final ArticleQueryService articleQueryService;

    /** 내 글 하나를 읽는다. 사용자 ID는 세션에서만 얻는다. */
    @GetMapping("/{articleId}")
    public CommonResponse<ArticleDetailResponse> findArticle(@AuthenticationPrincipal LoginUser loginUser,
                                                             @PathVariable Long articleId) {
        return CommonResponse.of(articleQueryService.findMyArticle(loginUser.userId(), articleId));
    }
}
