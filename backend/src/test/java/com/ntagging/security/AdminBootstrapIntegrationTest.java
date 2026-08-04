package com.ntagging.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 首管理员测试走真实 Runner、Service、Repository 与授权 SIT MySQL，不用 Mock 替代核心锁和持久化。 */
@SpringBootTest
@ActiveProfiles("test")
@ResourceLock("ntagging-admin-users")
class AdminBootstrapIntegrationTest {

    private static final String PREFIX = "codex_t7_";

    @Autowired
    private AdminBootstrapService bootstrapService;

    @Autowired
    private AdminUserRepository adminUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<String> createdUsernames = new ArrayList<>();

    @AfterEach
    void cleanOnlyExactRandomTask7AdministratorsAndVerifyTheirAbsence() {
        for (String username : createdUsernames) {
            jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
            Integer residue = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username);
            assertThat(residue).as("本测试随机管理员必须精确清理").isZero();
        }
    }

    @Test
    void runnerCreatesTheFirstEnabledAdministratorWithNormalizedUsernameAndBcryptHash() throws Exception {
        List<AdminSnapshot> baseline = readAdminSnapshots();
        String username = randomUsername();
        String password = "Aa1!" + "x".repeat(68);
        AdminBootstrapRunner runner = new AdminBootstrapRunner(bootstrapService, "  " + username.toUpperCase() + "  ", password);

        runner.run(null);

        if (baseline.isEmpty()) {
            AdminUser saved = adminUserRepository.findByUsername(username).orElseThrow();
            assertThat(saved.isEnabled()).isTrue();
            assertThat(saved.getPasswordHash()).doesNotContain(password);
            assertThat(passwordEncoder.matches(password, saved.getPasswordHash())).isTrue();
        } else {
            assertThat(adminUserRepository.findByUsername(username)).isEmpty();
            assertBaselineUnchanged(baseline);
        }
    }

    @Test
    void existingAdministratorIsNeverOverwrittenAndNoSecondAccountIsCreated() {
        List<AdminSnapshot> baseline = readAdminSnapshots();
        if (baseline.isEmpty()) {
            String existingUsername = randomUsername();
            insertAdmin(existingUsername, passwordEncoder.encode("Existing-Secret-61!"));
            baseline = readAdminSnapshots();
        }
        String attemptedUsername = randomUsername();

        assertThat(bootstrapService.bootstrap(attemptedUsername, "Another-Secret-84!")).isFalse();

        assertThat(adminUserRepository.findByUsername(attemptedUsername)).isEmpty();
        assertBaselineUnchanged(baseline);
    }

    @Test
    void missingPairedConfigurationAndWeakPasswordFailWithoutLeakingValuesOrWritingRows() {
        List<AdminSnapshot> baseline = readAdminSnapshots();
        String username = randomUsername();
        assertThatThrownBy(() -> new AdminBootstrapRunner(bootstrapService, username, "").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("both")
                .hasMessageNotContaining(username);

        if (baseline.isEmpty()) {
            for (String invalidPassword : List.of(
                    "weak-password",
                    "Valid-Secret-42!é",
                    "Aa1!" + "x".repeat(69))) {
                assertThatThrownBy(() -> bootstrapService.bootstrap(username, invalidPassword))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageNotContaining(invalidPassword);
            }
            assertThat(adminUserRepository.findByUsername(username)).isEmpty();
        } else {
            assertThat(bootstrapService.bootstrap(username, "weak-password")).isFalse();
            assertBaselineUnchanged(baseline);
        }
    }

    @Test
    void concurrentFirstStartupCreatesAtMostOneAdministrator() throws Exception {
        List<AdminSnapshot> baseline = readAdminSnapshots();
        String usernameOne = randomUsername();
        String usernameTwo = randomUsername();
        CyclicBarrier startTogether = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = executor.submit(() -> {
                startTogether.await(10, TimeUnit.SECONDS);
                return bootstrapService.bootstrap(usernameOne, "Concurrent-Secret-41!");
            });
            Future<Boolean> second = executor.submit(() -> {
                startTogether.await(10, TimeUnit.SECONDS);
                return bootstrapService.bootstrap(usernameTwo, "Concurrent-Secret-52!");
            });

            List<Boolean> results = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            if (baseline.isEmpty()) {
                assertThat(results).containsExactlyInAnyOrder(true, false);
                long createdCount = List.of(usernameOne, usernameTwo).stream()
                        .filter(username -> adminUserRepository.findByUsername(username).isPresent())
                        .count();
                assertThat(createdCount).isEqualTo(1);
            } else {
                assertThat(results).containsOnly(false);
                assertThat(adminUserRepository.findByUsername(usernameOne)).isEmpty();
                assertThat(adminUserRepository.findByUsername(usernameTwo)).isEmpty();
                assertBaselineUnchanged(baseline);
            }
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    private String randomUsername() {
        String username = PREFIX + UUID.randomUUID().toString().replace("-", "");
        createdUsernames.add(username);
        return username;
    }

    private void insertAdmin(String username, String passwordHash) {
        jdbcTemplate.update("""
                        INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                        VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                        """, username, passwordHash);
    }

    /** 只读记录测试开始时的合法管理员事实，用于证明非空共享库走严格 no-op，且不输出密码摘要。 */
    private List<AdminSnapshot> readAdminSnapshots() {
        return jdbcTemplate.query(
                "SELECT id, username, password_hash, enabled FROM admin_users ORDER BY id",
                (resultSet, rowNumber) -> new AdminSnapshot(
                        resultSet.getLong("id"),
                        resultSet.getString("username"),
                        resultSet.getString("password_hash"),
                        resultSet.getBoolean("enabled")));
    }

    private void assertBaselineUnchanged(List<AdminSnapshot> baseline) {
        assertThat(adminUserRepository.count()).isEqualTo(baseline.size());
        for (int index = 0; index < baseline.size(); index++) {
            AdminSnapshot snapshot = baseline.get(index);
            Integer matchingRows = jdbcTemplate.queryForObject("""
                            SELECT COUNT(*) FROM admin_users
                            WHERE id = ? AND username = ? AND password_hash = ? AND enabled = ?
                            """, Integer.class,
                    snapshot.id(), snapshot.username(), snapshot.passwordHash(), snapshot.enabled());
            assertThat(matchingRows).as("基线管理员第 %s 行必须保持不变", index).isEqualTo(1);
        }
    }

    private record AdminSnapshot(long id, String username, String passwordHash, boolean enabled) {
    }
}
