package com.laterbox.user.domain.repository;

import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 계정 저장소.
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByRole(UserRole role);

    long countByStatus(UserStatus status);

    List<User> findByRoleAndStatusInOrderByCreatedAtDescIdDesc(UserRole role, Collection<UserStatus> statuses);
}
