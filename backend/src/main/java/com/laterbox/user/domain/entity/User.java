package com.laterbox.user.domain.entity;

import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 관리자, 회원, 데모 계정. 비밀번호는 BCrypt 해시만 가진다(SEC-01).
 */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;     // 아이디

    private String passwordHash; // BCrypt 해시

    private String name;         // 이름

    @Enumerated(EnumType.STRING)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    private UserStatus status;

    @Column(updatable = false)
    private Instant createdAt;   // 신청일

    private Instant updatedAt;

    /**
     * 새 계정을 만든다. 비밀번호는 이미 해시한 값을 받는다.
     */
    public static User create(String username, String passwordHash, String name,
                              UserRole role, UserStatus status, Instant now) {
        User user = new User();
        user.username = username;
        user.passwordHash = passwordHash;
        user.name = name;
        user.role = role;
        user.status = status;
        user.createdAt = now;
        user.updatedAt = now;
        return user;
    }

    /** 계정 상태를 바꾼다. 어떤 상태에서 바꿀 수 있는지는 서비스가 정한다. */
    public void changeStatus(UserStatus status, Instant now) {
        this.status = status;
        this.updatedAt = now;
    }
}
