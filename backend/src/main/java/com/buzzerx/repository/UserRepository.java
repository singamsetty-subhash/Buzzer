package com.buzzerx.repository;

import com.buzzerx.entity.AccountStatus;
import com.buzzerx.entity.RoleName;
import com.buzzerx.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    long countByRoleName(RoleName roleName);
    long countByRoleNameAndAccountStatus(RoleName roleName, AccountStatus status);
    List<User> findByRoleName(RoleName roleName);
}
