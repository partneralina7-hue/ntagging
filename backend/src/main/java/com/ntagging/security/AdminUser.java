package com.ntagging.security;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 现有 admin_users 表的最小持久化映射。 */
@Entity
@Table(name = "admin_users")
public class AdminUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Column(nullable = false)
    private boolean enabled;

    protected AdminUser() {
        // 仅供 JPA 构造实体。
    }

    /** 首次初始化只能通过这一工厂创建启用管理员，密码参数必须已经是 BCrypt 摘要。 */
    public static AdminUser createEnabled(String username, String passwordHash) {
        AdminUser admin = new AdminUser();
        admin.username = username;
        admin.passwordHash = passwordHash;
        admin.enabled = true;
        return admin;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }
}
