package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.domain.rule.ManualContentBuilder;
import com.laterbox.article.dto.request.ManualContentRequest;
import com.laterbox.article.dto.response.ArticleDetailResponse;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.global.error.FieldBusinessException;
import com.laterbox.global.error.FieldErrorDetail;
import com.laterbox.global.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * 본문 직접 넣기(PRD FR-18, Task 111)의 앞 단계. 트랜잭션 없이 입력을 다듬고 본문을 만든 뒤(CPU 작업),
 * 저장은 ArticleManualContentWriter의 트랜잭션에 넘긴다. 큰 입력을 정제하는 동안 글 행 잠금을 쥐지 않기 위해서다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@EnableConfigurationProperties(ContentProperties.class)
public class ArticleManualContentService {

    private static final Pattern CONTROL_OR_LINE_BREAK = Pattern.compile("[\\p{Cntrl}\\u2028\\u2029]+");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u3000]+");

    private final ArticleRepository articleRepository;
    private final ArticleManualContentWriter writer;
    private final ContentProperties contentProperties;

    /**
     * 글에 본문을 넣거나 다시 넣고, 바뀐 글을 돌려준다.
     * 예: 사용자 7이 글 42에 text만 보내면 문단으로 나눠 저장하고 MANUAL로 표시한다. 남의 글이면 404다.
     */
    public ArticleDetailResponse putContent(LoginUser loginUser, Long articleId, ManualContentRequest request) {
        // 1. 제목을 다듬는다. 제어문자·줄바꿈은 공백이 되고, 비면 지금 제목을 유지한다
        String title = normalizeTitle(request.title());

        // 2. 내 글인지 가볍게 확인하고 정제에 쓸 원래 주소를 얻는다(상태 판정은 잠근 뒤 Writer가 다시 한다).
        //    남의 글·없는 글에는 큰 입력을 정제하느라 CPU를 쓰지 않는다
        String originalUrl = articleRepository.findByIdAndUserIdAndDeletedAtIsNull(articleId, loginUser.userId())
                .orElseThrow(() -> new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "없거나 다른 사용자의 글"))
                .getOriginalUrl();

        // 3. 본문을 만든다(트랜잭션 밖). 쓸 글자가 없으면 400이다
        ManualContentBuilder.Built built = ManualContentBuilder.build(request.text(), request.html(), originalUrl,
                contentProperties.maxSanitizedLength());
        if (built.htmlError() != null) {
            // 예외 클래스 이름만 남긴다. 본문·제목은 남기지 않는다(SEC-08)
            log.warn("붙여넣은 HTML 처리 실패, 텍스트로 저장: articleId={}, reason={}", articleId, built.htmlError());
        }
        if (built.html().isEmpty()) {
            throw new FieldBusinessException(ErrorCode.VALIDATION_ERROR, "직접 넣은 본문에 쓸 글자가 없음",
                    new FieldErrorDetail("text", "본문을 입력해 주세요."));
        }

        // 4. 저장은 한 트랜잭션에서 한다
        return writer.write(loginUser, articleId, title, built);
    }

    // 제어문자·줄바꿈을 공백으로 바꾸고 연속 공백을 줄인 뒤 500자를 확인한다. 비면 null(지금 제목 유지)
    private String normalizeTitle(String title) {
        if (title == null) {
            return null;
        }
        String cleaned = CONTROL_OR_LINE_BREAK.matcher(title).replaceAll(" ");
        cleaned = SPACES.matcher(cleaned).replaceAll(" ").strip();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (cleaned.length() > ManualContentRequest.MAX_TITLE_LENGTH) {
            throw new FieldBusinessException(ErrorCode.VALIDATION_ERROR, "제목이 500자를 넘음",
                    new FieldErrorDetail("title", "제목은 500자 이하로 입력해 주세요."));
        }
        return cleaned;
    }
}
