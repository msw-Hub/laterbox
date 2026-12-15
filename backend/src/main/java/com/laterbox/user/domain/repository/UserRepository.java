package com.laterbox.user.domain.repository;

import com.laterbox.user.domain.entity.User;
import com.laterbox.user.domain.enums.UserRole;
import com.laterbox.user.domain.enums.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    // 엔티티 캐시를 거치지 않고 지금 DB의 상태만 읽는다
    @Query("select u.status from User u where u.id = :id")
    Optional<UserStatus> findStatusById(@Param("id") Long id);

    List<User> findByRoleAndStatusInOrderByCreatedAtDescIdDesc(UserRole role, Collection<UserStatus> statuses);
}
