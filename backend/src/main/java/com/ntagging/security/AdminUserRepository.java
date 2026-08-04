package com.ntagging.security;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** 管理员认证只复用现有账号表，不引入任何并行身份数据源。 */
public interface AdminUserRepository extends JpaRepository<AdminUser, Long> {

    Optional<AdminUser> findByUsername(String username);
}
