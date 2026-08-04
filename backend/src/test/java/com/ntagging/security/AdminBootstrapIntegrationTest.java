package com.ntagging.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

    @BeforeEach
    void requireAnEmptyAdministratorTableWithoutTouchingExistingData() {
        assertThat(adminUserRepository.count())
                .as("共享 SIT 存在非本测试管理员时必须停止，不能删除或覆盖既有数据")
                .isZero();
    }

    @AfterEach
    void cleanOnlyRandomTask7AdministratorsAndVerifyZeroResidue() {
        for (String username : createdUsernames) {
            jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
        }
        Integer residue = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_users WHERE username LIKE ? ESCAPE '='",
                Integer.class,
                "codex=_t7=_%");
        assertThat(residue).isZero();
    }

    @Test
    void runnerCreatesTheFirstEnabledAdministratorWithNormalizedUsernameAndBcryptHash() throws Exception {
        String username = randomUsername();
        String password = "Bootstrap-Secret-73!";
        AdminBootstrapRunner runner = new AdminBootstrapRunner(bootstrapService, "  " + username.toUpperCase() + "  ", password);

        runner.run(null);

        AdminUser saved = adminUserRepository.findByUsername(username).orElseThrow();
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.getPasswordHash()).doesNotContain(password);
        assertThat(passwordEncoder.matches(password, saved.getPasswordHash())).isTrue();
    }

    @Test
    void existingAdministratorIsNeverOverwrittenAndNoSecondAccountIsCreated() {
        String existingUsername = randomUsername();
        String existingPassword = "Existing-Secret-61!";
        String existingHash = passwordEncoder.encode(existingPassword);
        insertAdmin(existingUsername, existingHash);
        String attemptedUsername = randomUsername();

        assertThat(bootstrapService.bootstrap(attemptedUsername, "Another-Secret-84!")).isFalse();

        assertThat(adminUserRepository.count()).isEqualTo(1);
        assertThat(adminUserRepository.findByUsername(existingUsername).orElseThrow().getPasswordHash()).isEqualTo(existingHash);
        assertThat(adminUserRepository.findByUsername(attemptedUsername)).isEmpty();
    }

    @Test
    void missingPairedConfigurationAndWeakPasswordFailWithoutLeakingValuesOrWritingRows() {
        String username = randomUsername();
        assertThatThrownBy(() -> new AdminBootstrapRunner(bootstrapService, username, "").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("both")
                .hasMessageNotContaining(username);

        assertThatThrownBy(() -> bootstrapService.bootstrap(username, "weak-password"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("weak-password");
        assertThat(adminUserRepository.count()).isZero();
    }

    @Test
    void concurrentFirstStartupCreatesAtMostOneAdministrator() throws Exception {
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

            assertThat(List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(adminUserRepository.count()).isEqualTo(1);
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
}
