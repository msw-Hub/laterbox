package com.laterbox.user.dto.response;

import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserStatus;

import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * 회원 관리 화면의 회원 한 명(docs/API.md 12~16번). PRD FR-15가 정한 값만 담는다(글·비밀번호 해시 없음).
 */
public record MemberResponse(
        Long id,
        String name,
        String username,
        UserStatus status,
        OffsetDateTime appliedAt // 신청일(Asia/Seoul)
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public static MemberResponse from(User user) {
        return new MemberResponse(user.getId(), user.getName(), user.getUsername(), user.getStatus(),
                user.getCreatedAt().atZone(SEOUL).toOffsetDateTime());
    }
}
