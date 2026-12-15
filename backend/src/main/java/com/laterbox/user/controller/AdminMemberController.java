package com.laterbox.user.controller;

import com.laterbox.global.common.CommonResponse;
import com.laterbox.user.dto.response.MemberListResponse;
import com.laterbox.user.dto.response.MemberResponse;
import com.laterbox.user.service.MemberAdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 관리 API (docs/API.md 12~16번). 관리자만 부를 수 있다. 역할 검사는 SecurityConfig가 한다(SEC-09).
 */
@RestController
@RequestMapping("/api/admin/members")
@RequiredArgsConstructor
public class AdminMemberController {

    private final MemberAdminService memberAdminService;

    /** 승인 대기와 기존 회원 목록. */
    @GetMapping
    public CommonResponse<MemberListResponse> list() {
        return CommonResponse.of(memberAdminService.findMembers());
    }

    /** 가입 승인. */
    @PostMapping("/{memberId}/approve")
    public CommonResponse<MemberResponse> approve(@PathVariable Long memberId) {
        return CommonResponse.of(memberAdminService.approve(memberId));
    }

    /** 가입 거절. 신청 정보를 지운다. */
    @PostMapping("/{memberId}/reject")
    public CommonResponse<Void> reject(@PathVariable Long memberId) {
        memberAdminService.reject(memberId);
        return CommonResponse.empty();
    }

    /** 이용 중지. 그 회원의 세션을 바로 끝낸다. */
    @PostMapping("/{memberId}/suspend")
    public CommonResponse<MemberResponse> suspend(@PathVariable Long memberId) {
        return CommonResponse.of(memberAdminService.suspend(memberId));
    }

    /** 다시 허용. */
    @PostMapping("/{memberId}/restore")
    public CommonResponse<MemberResponse> restore(@PathVariable Long memberId) {
        return CommonResponse.of(memberAdminService.restore(memberId));
    }
}
