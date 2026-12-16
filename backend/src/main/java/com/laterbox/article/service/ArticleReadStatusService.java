package com.laterbox.article.service;

import com.laterbox.article.domain.repository.ArticleRepository;
import com.laterbox.article.dto.response.ReadStatusResponse;
import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * 읽음 표시(PRD FR-12, Task 100). 글을 열기만 해서는 바뀌지 않고 이 요청으로만 바뀐다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleReadStatusService {

    private final ArticleRepository articleRepository;
    private final Clock clock;

    /**
     * 로그인한 사용자의 글 읽음 여부를 바꾼다. 예: 사용자 7이 글 42를 읽음으로 바꾸면 {id: 42, isRead: true}를 돌려준다.
     * 남의 글·없는 글·삭제한 글은 404다(SEC-07).
     */
    @Transactional
    public ReadStatusResponse change(Long userId, Long articleId, boolean isRead) {
        // 조건에 사용자 ID를 넣어 갱신한다. 0건이면 내 글이 아니다
        int updated = articleRepository.updateReadStatus(articleId, userId, isRead, clock.instant());
        if (updated == 0) {
            throw new BusinessException(ErrorCode.ARTICLE_NOT_FOUND, "읽음 변경 대상 없음(남의 글·없는 글·삭제한 글)");
        }
        return new ReadStatusResponse(articleId, isRead);
    }
}
