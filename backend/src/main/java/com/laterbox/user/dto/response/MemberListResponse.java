package com.laterbox.user.dto.response;

import java.util.List;

/**
 * 회원 목록(docs/API.md 12번). 승인 대기와 그 밖의 회원을 나눠 담고, 둘 다 최신 신청순이다.
 */
public record MemberListResponse(
        List<MemberResponse> pendingMembers, // 승인 대기
        List<MemberResponse> members         // 승인됨·이용 중지
) {
}
