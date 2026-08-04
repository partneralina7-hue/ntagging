package com.ntagging.security;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** 在已有 admin_users 表为空时，以数据库级互斥锁创建唯一首管理员。 */
@Service
public class AdminBootstrapService {

    private static final String LOCK_NAME = "ntagging:first-admin-bootstrap";
    private static final int LOCK_TIMEOUT_SECONDS = 10;

    private final DataSource dataSource;
    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

    public AdminBootstrapService(
            DataSource dataSource,
            AdminUserRepository adminUserRepository,
            PasswordEncoder passwordEncoder,
            PlatformTransactionManager transactionManager) {
        this.dataSource = dataSource;
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * 独立连接持有 MySQL 命名锁，业务事务提交后才释放。这样即使表为空，两个实例也不能同时
     * 观察到“无管理员”；同时不需要为初始化状态新增第五张表或哨兵数据。
     */
    public boolean bootstrap(String configuredUsername, String configuredPassword) {
        try (Connection lockConnection = dataSource.getConnection()) {
            acquireLock(lockConnection);
            try {
                Boolean created = transactionTemplate.execute(status -> createWithinTransaction(
                        configuredUsername, configuredPassword));
                return Boolean.TRUE.equals(created);
            } finally {
                releaseLock(lockConnection);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Administrator bootstrap database lock failed.", exception);
        }
    }

    private boolean createWithinTransaction(String configuredUsername, String configuredPassword) {
        if (adminUserRepository.count() > 0) {
            return false;
        }
        String username = AdminCredentialPolicy.normalizeUsername(configuredUsername);
        if (!AdminCredentialPolicy.isValidUsername(username)) {
            throw new IllegalArgumentException("Administrator bootstrap username is invalid.");
        }
        if (!AdminCredentialPolicy.isStrongPassword(configuredPassword)) {
            throw new IllegalArgumentException("Administrator bootstrap password does not meet requirements.");
        }
        adminUserRepository.saveAndFlush(AdminUser.createEnabled(username, passwordEncoder.encode(configuredPassword)));
        return true;
    }

    private void acquireLock(Connection connection) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK(?, ?)")) {
            statement.setString(1, LOCK_NAME);
            statement.setInt(2, LOCK_TIMEOUT_SECONDS);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || result.getInt(1) != 1) {
                    throw new IllegalStateException("Administrator bootstrap lock could not be acquired.");
                }
            }
        }
    }

    private void releaseLock(Connection connection) {
        try (PreparedStatement statement = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            statement.setString(1, LOCK_NAME);
            statement.executeQuery().close();
        } catch (SQLException ignored) {
            // 连接关闭也会释放 MySQL 命名锁；这里不能用释放异常覆盖原始初始化结果。
        }
    }
}
