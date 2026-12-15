package com.laterbox.user.service;

import com.laterbox.global.error.BusinessException;
import com.laterbox.global.error.ErrorCode;
import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import com.laterbox.user.domain.repository.UserRepository;
import com.laterbox.user.dto.response.MemberListResponse;
import com.laterbox.user.dto.response.MemberResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 회원 승인·거절·이용 중지·다시 허용 (PRD FR-15, SEC-09). 대상은 회원 역할만이고 관리자·데모는 다루지 않는다.
 */
@Slf4j
@Service
public class MemberAdminService {

    private final UserRepository userRepository;
    private final FindByIndexNameSessionRepository<? extends Session> sessionRepository;
    private final Clock clock;

    public MemberAdminService(UserRepository userRepository,
                              FindByIndexNameSessionRepository<? extends Session> sessionRepository, Clock clock) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.clock = clock;
    }

    /** 승인 대기 회원과 그 밖의 회원을 최신 신청순으로 돌려준다. */
    @Transactional(readOnly = true)
    public MemberListResponse findMembers() {
        List<MemberResponse> pending = new ArrayList<>();
        for (User user : userRepository.findByRoleAndStatusInOrderByCreatedAtDescIdDesc(
                UserRole.MEMBER, Set.of(UserStatus.PENDING))) {
            pending.add(MemberResponse.from(user));
        }
        List<MemberResponse> members = new ArrayList<>();
        for (User user : userRepository.findByRoleAndStatusInOrderByCreatedAtDescIdDesc(
                UserRole.MEMBER, Set.of(UserStatus.APPROVED, UserStatus.SUSPENDED))) {
            members.add(MemberResponse.from(user));
        }
        return new MemberListResponse(pending, members);
    }

    /** 승인 대기 → 승인됨. */
    @Transactional
    public MemberResponse approve(Long memberId) {
        return changeStatus(memberId, UserStatus.PENDING, UserStatus.APPROVED);
    }

    /** 승인 대기 신청을 거절한다. 신청 정보는 행째 지운다(PRD 2장, 6.4). */
    @Transactional
    public void reject(Long memberId) {
        User member = findManageable(memberId, UserStatus.PENDING);
        userRepository.delete(member);
        log.info("가입 신청을 거절해 지웠습니다 memberId={}", memberId);
    }

    /**
     * 승인됨 → 이용 중지. 상태를 먼저 바꿔 저장한 뒤 그 회원의 세션을 모두 지운다.
     * 순서가 반대면, 세션을 지운 직후 들어온 로그인이 아직 승인 상태를 보고 새 세션을 만들 수 있다.
     * 글과 작업은 건드리지 않는다(작업은 큐의 가져오기 조건이 멈춘다, PRD 4.3).
     */
    public MemberResponse suspend(Long memberId) {
        // 1. 상태를 바꿔 바로 저장한다(이 메서드는 트랜잭션 밖이라 saveAndFlush에서 확정된다)
        User member = findManageable(memberId, UserStatus.APPROVED);
        member.changeStatus(UserStatus.SUSPENDED, Instant.now(clock));
        userRepository.saveAndFlush(member);

        // 2. 아이디로 색인된 그 회원의 세션을 모두 지운다(SEC-09)
        Set<String> sessionIds = sessionRepository.findByPrincipalName(member.getUsername()).keySet();
        for (String sessionId : sessionIds) {
            sessionRepository.deleteById(sessionId);
        }
        log.info("회원 이용을 중지했습니다 memberId={} 끝낸 세션={}", memberId, sessionIds.size());
        return MemberResponse.from(member);
    }

    /** 이용 중지 → 승인됨. */
    @Transactional
    public MemberResponse restore(Long memberId) {
        return changeStatus(memberId, UserStatus.SUSPENDED, UserStatus.APPROVED);
    }

    // 지금 상태가 from인 회원만 to로 바꾼다
    private MemberResponse changeStatus(Long memberId, UserStatus from, UserStatus to) {
        User member = findManageable(memberId, from);
        member.changeStatus(to, Instant.now(clock));
        log.info("회원 상태를 바꿨습니다 memberId={} {}→{}", memberId, from, to);
        return MemberResponse.from(member);
    }

    /**
     * 처리할 수 있는 회원을 찾는다.
     * 없으면 404, 관리자·데모면 400 MEMBER_NOT_MANAGEABLE, 상태가 맞지 않으면 409 INVALID_MEMBER_STATUS다.
     */
    private User findManageable(Long memberId, UserStatus expected) {
        User member = userRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND, "없는 회원"));
        if (member.getRole() != UserRole.MEMBER) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_MANAGEABLE, "관리자·데모 계정 대상");
        }
        if (member.getStatus() != expected) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS,
                    "상태 불일치 기대=" + expected + " 실제=" + member.getStatus());
        }
        return member;
    }
}
