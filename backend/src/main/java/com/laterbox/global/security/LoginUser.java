package com.laterbox.global.security;

import com.laterbox.user.domain.enums.UserRole;
import org.springframework.security.core.AuthenticatedPrincipal;

import java.io.Serializable;

/**
 * 세션에 담는 로그인 사용자. 세션은 DB에 직렬화해 저장하므로 Serializable이다.
 * getName()이 아이디를 돌려주므로 Spring Session이 PRINCIPAL_NAME으로 색인한다(이용 중지 때 그 회원 세션을 찾는 데 쓴다).
 */
public record LoginUser(
        Long userId,     // 사용자 ID
        String username, // 아이디
        UserRole role    // 역할
) implements AuthenticatedPrincipal, Serializable {

    @Override
    public String getName() {
        return username;
    }
}
