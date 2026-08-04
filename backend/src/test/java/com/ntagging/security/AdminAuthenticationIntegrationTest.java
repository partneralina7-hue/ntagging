package com.ntagging.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ntagging.security.dto.LoginRequest;
import com.ntagging.security.dto.PasswordChangeRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通过真实 MockMvc、Spring Security、业务服务、Repository 与 MySQL 验证管理员认证边界。
 *
 * <p>每个测试管理员都带随机前缀，清理仅按本次精确用户名执行，并在测试结束后反查零残留。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAuthenticationIntegrationTest {

    private static final List<String> CREATED_USERNAMES = new ArrayList<>();
    private static JdbcTemplate sharedJdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CountingPasswordEncoder countingPasswordEncoder;

    @Autowired
    private ServerProperties serverProperties;

    /** 显式依赖任务目标，确保 RED 阶段因认证能力缺失而失败。 */
    @Autowired
    private AuthController authController;

    @Autowired
    void captureJdbcTemplate(JdbcTemplate template) {
        sharedJdbcTemplate = template;
    }

    @AfterAll
    static void assertSuiteLeavesNoAdminRows() {
        if (sharedJdbcTemplate == null) {
            return;
        }
        synchronized (CREATED_USERNAMES) {
            for (String username : CREATED_USERNAMES) {
                sharedJdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
                Integer count = sharedJdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username);
                assertThat(count).isZero();
            }
            assertThat(countT3Rows(sharedJdbcTemplate)).isZero();
        }

        List<String> tables = sharedJdbcTemplate.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                """, String.class);
        assertThat(tables).containsExactlyInAnyOrder(
                "admin_users", "product_categories", "products", "inquiries", "flyway_schema_history");
    }

    @Test
    void csrfEndpointAndProductionSessionCookieDefaultsAreSecure() throws Exception {
        assertThat(authController).isNotNull();

        MvcResult result = mockMvc.perform(get("/api/admin/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andReturn();

        assertThat(result.getResponse().getCookie("XSRF-TOKEN").isHttpOnly()).isFalse();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertThat(body.path("token").asText())
                .as("接口返回的 token 与 XSRF-TOKEN Cookie 原值都必须可直接写入默认 Header")
                .isEqualTo(result.getResponse().getCookie("XSRF-TOKEN").getValue());
        assertThat(serverProperties.getServlet().getSession().getTimeout()).hasMinutes(30);
        assertThat(serverProperties.getServlet().getSession().getCookie().getHttpOnly()).isTrue();
        assertThat(serverProperties.getServlet().getSession().getCookie().getSecure()).isTrue();
        assertThat(serverProperties.getServlet().getSession().getCookie().getSameSite().name())
                .isEqualToIgnoringCase("lax");
    }

    @Test
    void loginCreatesMigratedSessionAndPublicCatalogRemainsAnonymous() throws Exception {
        withAdmin(true, fixture -> {
            Csrf csrf = csrf();
            MockHttpSession originalSession = new MockHttpSession();
            String originalSessionId = originalSession.getId();

            mockMvc.perform(post("/api/admin/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson(fixture.username(), fixture.password())))
                    .andExpect(status().isForbidden());

            MvcResult login = mockMvc.perform(post("/api/admin/auth/login")
                            .session(originalSession)
                            .cookie(csrf.cookie())
                            .header(csrf.headerName(), csrf.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson(fixture.username(), fixture.password())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").isString())
                    .andExpect(jsonPath("$.username").value(fixture.username()))
                    .andReturn();

            MockHttpSession authenticatedSession = (MockHttpSession) login.getRequest().getSession(false);
            assertThat(authenticatedSession).isNotNull();
            assertThat(authenticatedSession.getId()).isNotEqualTo(originalSessionId);

            mockMvc.perform(get("/api/admin/auth/session").session(authenticatedSession))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").isString())
                    .andExpect(jsonPath("$.username").value(fixture.username()));
            mockMvc.perform(get("/api/categories")).andExpect(status().isOk());
            mockMvc.perform(get("/api/products")).andExpect(status().isOk());

            SecurityContext storedContext = (SecurityContext) authenticatedSession.getAttribute(
                    HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            String storedHash = jdbcTemplate.queryForObject(
                    "SELECT password_hash FROM admin_users WHERE username = ?", String.class, fixture.username());
            assertThat(storedContext.getAuthentication().getPrincipal()).isEqualTo(fixture.username());
            assertThat(storedContext.getAuthentication().getCredentials()).isNull();
            assertThat(storedContext.toString()).doesNotContain(storedHash);
        });
    }

    @Test
    void responseBodyCsrfTokenCanAuthenticate() throws Exception {
        withAdmin(true, fixture -> {
            Csrf csrf = csrf();
            mockMvc.perform(post("/api/admin/auth/login")
                            .with(request -> {
                                request.setRemoteAddr("127.0.0.21");
                                return request;
                            })
                            .cookie(csrf.cookie())
                            .header(csrf.headerName(), csrf.bodyToken())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(loginJson(fixture.username(), fixture.password())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.username").value(fixture.username()));
        });
    }

    @Test
    void authenticationFailuresAreIndistinguishableAndAdminPathsReturn401() throws Exception {
        withAdmins(List.of(true, false), fixtures -> {
            AdminFixture enabled = fixtures.get(0);
            AdminFixture disabled = fixtures.get(1);

            assertInvalidLogin(enabled.username(), enabled.password() + "x", "127.0.0.31");
            assertInvalidLogin(enabled.username() + "_missing", enabled.password(), "127.0.0.32");
            countingPasswordEncoder.resetMatches();
            assertInvalidLogin(disabled.username(), disabled.password(), "127.0.0.33");
            assertThat(countingPasswordEncoder.matchCount())
                    .as("停用账号仍须完成与普通密码错误等价的 BCrypt 匹配路径")
                    .isEqualTo(1);

            mockMvc.perform(get("/api/admin/auth/session")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/admin/private")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/api/admin/private").with(user("viewer").roles("VIEWER")))
                    .andExpect(status().isForbidden());
        });
    }

    @Test
    void passwordRequestObjectsNeverExposePasswordValuesThroughToString() {
        LoginRequest loginRequest = new LoginRequest("administrator", "login-sensitive-value");
        PasswordChangeRequest passwordRequest =
                new PasswordChangeRequest("current-sensitive-value", "new-sensitive-value");

        assertThat(loginRequest.toString()).doesNotContain("administrator", "login-sensitive-value");
        assertThat(passwordRequest.toString())
                .doesNotContain("current-sensitive-value", "new-sensitive-value");
    }

    @Test
    void sixthFailureIsRateLimitedAndKeysAreIsolatedByNormalizedUsernameAndRemoteAddress() throws Exception {
        withAdmin(true, fixture -> {
            for (int attempt = 1; attempt <= 5; attempt++) {
                assertInvalidLogin("  " + fixture.username().toUpperCase() + "  ", "wrong-value", "127.0.0.41");
            }
            performLogin(fixture.username(), "wrong-value", "127.0.0.41")
                    .andExpect(status().isTooManyRequests());

            // 相同用户名但不同远端地址、相同地址但不同用户名均拥有独立窗口。
            performLogin(fixture.username(), "wrong-value", "127.0.0.42")
                    .andExpect(status().isUnauthorized());
            performLogin(fixture.username() + "_other", "wrong-value", "127.0.0.41")
                    .andExpect(status().isUnauthorized());
        });
    }

    @Test
    void concurrentFailuresForSameKeyAllowExactlyFiveAuthenticationAttempts() throws Exception {
        withAdmin(true, fixture -> {
            int requestCount = 6;
            List<Csrf> csrfTokens = new ArrayList<>();
            for (int index = 0; index < requestCount; index++) {
                csrfTokens.add(csrf());
            }
            ExecutorService executor = Executors.newFixedThreadPool(requestCount);
            CyclicBarrier startTogether = new CyclicBarrier(requestCount);
            try {
                List<Future<Integer>> futures = new ArrayList<>();
                for (Csrf csrf : csrfTokens) {
                    futures.add(executor.submit(() -> {
                        startTogether.await(10, TimeUnit.SECONDS);
                        return mockMvc.perform(post("/api/admin/auth/login")
                                        .with(request -> {
                                            request.setRemoteAddr("127.0.0.45");
                                            return request;
                                        })
                                        .cookie(csrf.cookie())
                                        .header(csrf.headerName(), csrf.token())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(loginJson(fixture.username(), "wrong-concurrent-value")))
                                .andReturn().getResponse().getStatus();
                    }));
                }

                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> future : futures) {
                    statuses.add(future.get(30, TimeUnit.SECONDS));
                }
                assertThat(statuses.stream().filter(code -> code == 401).count()).isEqualTo(5);
                assertThat(statuses.stream().filter(code -> code == 429).count()).isEqualTo(1);
            } finally {
                executor.shutdownNow();
                assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
            }
        });
    }

    @Test
    void residuePrefixQueryCanDetectAndThenClearATestAdministrator() {
        String username = "codex_t3_" + UUID.randomUUID();
        int before = countT3Rows(jdbcTemplate);
        try {
            jdbcTemplate.update("""
                            INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                            VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                            """, username, passwordEncoder.encode("Residue-Probe-Secret-58!"));
            synchronized (CREATED_USERNAMES) {
                CREATED_USERNAMES.add(username);
            }
            assertThat(countT3Rows(jdbcTemplate)).isEqualTo(before + 1);
        } finally {
            cleanupAndAssertNoResidue(username);
        }
        assertThat(countT3Rows(jdbcTemplate)).isEqualTo(before);
    }

    @Test
    void successfulLoginClearsFailureCounter() throws Exception {
        withAdmin(true, fixture -> {
            for (int attempt = 1; attempt <= 4; attempt++) {
                assertInvalidLogin(fixture.username(), "wrong-value", "127.0.0.51");
            }
            performLogin(fixture.username(), fixture.password(), "127.0.0.51")
                    .andExpect(status().isOk());
            for (int attempt = 1; attempt <= 5; attempt++) {
                assertInvalidLogin(fixture.username(), "wrong-value", "127.0.0.51");
            }
            performLogin(fixture.username(), "wrong-value", "127.0.0.51")
                    .andExpect(status().isTooManyRequests());
        });
    }

    @Test
    void passwordChangeValidatesCurrentAndStrengthThenInvalidatesOldSessionAndPassword() throws Exception {
        withAdmin(true, fixture -> {
            String newPassword = "New-Valid-Secret-93!";
            AuthenticatedClient client = login(fixture, "127.0.0.61");

            mockMvc.perform(put("/api/admin/auth/password")
                            .session(client.session())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordJson(fixture.password(), newPassword)))
                    .andExpect(status().isForbidden());

            mockMvc.perform(put("/api/admin/auth/password")
                            .session(client.session())
                            .cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordJson("incorrect-current", newPassword)))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(put("/api/admin/auth/password")
                            .session(client.session())
                            .cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordJson(fixture.password(), "weak-password")))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(put("/api/admin/auth/password")
                            .session(client.session())
                            .cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordJson(fixture.password(), fixture.password())))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(put("/api/admin/auth/password")
                            .session(client.session())
                            .cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordJson(fixture.password(), newPassword)))
                    .andExpect(status().isNoContent());

            mockMvc.perform(get("/api/admin/auth/session").session(client.session()))
                    .andExpect(status().isUnauthorized());
            assertInvalidLogin(fixture.username(), fixture.password(), "127.0.0.62");
            performLogin(fixture.username(), newPassword, "127.0.0.63")
                    .andExpect(status().isOk());

            String storedHash = jdbcTemplate.queryForObject(
                    "SELECT password_hash FROM admin_users WHERE username = ?", String.class, fixture.username());
            assertThat(storedHash).doesNotContain(newPassword);
            assertThat(passwordEncoder.matches(newPassword, storedHash)).isTrue();
        });
    }

    @Test
    void passwordChangeRejectsNonAsciiSpaceAndSeventyThreeBeforeBcryptThenAcceptsSeventyTwo() throws Exception {
        withAdmin(true, fixture -> {
            AuthenticatedClient client = login(fixture, "127.0.0.64");
            for (String invalidPassword : List.of(
                    "Valid-Secret-42!é",
                    "Valid Secret-42!",
                    "Aa1!" + "x".repeat(69))) {
                mockMvc.perform(put("/api/admin/auth/password")
                                .session(client.session())
                                .cookie(client.csrf().cookie())
                                .header(client.csrf().headerName(), client.csrf().token())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(passwordJson(fixture.password(), invalidPassword)))
                        .andExpect(status().isBadRequest());
            }

            String exactSeventyTwoCharacters = "Aa1!" + "x".repeat(68);
            mockMvc.perform(put("/api/admin/auth/password")
                            .session(client.session())
                            .cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(passwordJson(fixture.password(), exactSeventyTwoCharacters)))
                    .andExpect(status().isNoContent());

            String storedHash = jdbcTemplate.queryForObject(
                    "SELECT password_hash FROM admin_users WHERE username = ?", String.class, fixture.username());
            assertThat(passwordEncoder.matches(exactSeventyTwoCharacters, storedHash)).isTrue();
        });
    }

    @Test
    void logoutRequiresAuthenticationAndCsrfThenInvalidatesSessionAndDeletesCookie() throws Exception {
        withAdmin(true, fixture -> {
            Csrf anonymousCsrf = csrf();
            mockMvc.perform(post("/api/admin/auth/logout")
                            .cookie(anonymousCsrf.cookie())
                            .header(anonymousCsrf.headerName(), anonymousCsrf.token()))
                    .andExpect(status().isUnauthorized());

            AuthenticatedClient client = login(fixture, "127.0.0.71");
            mockMvc.perform(post("/api/admin/auth/logout").session(client.session()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/admin/auth/logout")
                            .session(client.session())
                            .cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token()))
                    .andExpect(status().isNoContent())
                    .andExpect(cookie().maxAge("JSESSIONID", 0));
            mockMvc.perform(get("/api/admin/auth/session").session(client.session()))
                    .andExpect(status().isUnauthorized());
        });
    }

    private void assertInvalidLogin(String username, String password, String remoteAddress) throws Exception {
        performLogin(username, password, remoteAddress)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid username or password."));
    }

    private org.springframework.test.web.servlet.ResultActions performLogin(
            String username, String password, String remoteAddress) throws Exception {
        Csrf csrf = csrf();
        return mockMvc.perform(post("/api/admin/auth/login")
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    return request;
                })
                .cookie(csrf.cookie())
                .header(csrf.headerName(), csrf.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginJson(username, password)));
    }

    private AuthenticatedClient login(AdminFixture fixture, String remoteAddress) throws Exception {
        Csrf csrf = csrf();
        MvcResult result = mockMvc.perform(post("/api/admin/auth/login")
                        .with(request -> {
                            request.setRemoteAddr(remoteAddress);
                            return request;
                        })
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(fixture.username(), fixture.password())))
                .andExpect(status().isOk())
                .andReturn();
        return new AuthenticatedClient((MockHttpSession) result.getRequest().getSession(false), csrf);
    }

    private Csrf csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        // 模拟标准 SPA：JavaScript 从 XSRF-TOKEN Cookie 读取原值并写入默认 Header。
        return new Csrf(body.path("headerName").asText(), body.path("token").asText(), cookie.getValue(), cookie);
    }

    private String loginJson(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(java.util.Map.of("username", username, "password", password));
    }

    private String passwordJson(String currentPassword, String newPassword) throws Exception {
        return objectMapper.writeValueAsString(
                java.util.Map.of("currentPassword", currentPassword, "newPassword", newPassword));
    }

    private void withAdmin(boolean enabled, AdminAssertion assertion) throws Exception {
        withAdmins(List.of(enabled), fixtures -> assertion.verify(fixtures.get(0)));
    }

    private void withAdmins(List<Boolean> enabledStates, AdminListAssertion assertion) throws Exception {
        List<AdminFixture> fixtures = new ArrayList<>();
        try {
            for (Boolean enabled : enabledStates) {
                fixtures.add(insertAdmin(enabled));
            }
            assertion.verify(fixtures);
        } finally {
            for (AdminFixture fixture : fixtures) {
                cleanupAndAssertNoResidue(fixture.username());
            }
        }
    }

    private AdminFixture insertAdmin(boolean enabled) {
        String username = "codex_t3_" + UUID.randomUUID();
        String password = "Original-Secret-47!";
        jdbcTemplate.update("""
                        INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                        VALUES (?, ?, ?, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                        """, username, passwordEncoder.encode(password), enabled);
        synchronized (CREATED_USERNAMES) {
            CREATED_USERNAMES.add(username);
        }
        return new AdminFixture(username, password);
    }

    private void cleanupAndAssertNoResidue(String username) {
        jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username);
        assertThat(count).isZero();
        synchronized (CREATED_USERNAMES) {
            CREATED_USERNAMES.remove(username);
        }
    }

    private static int countT3Rows(JdbcTemplate template) {
        return template.queryForObject(
                "SELECT COUNT(*) FROM admin_users WHERE username LIKE ? ESCAPE '='",
                Integer.class,
                "codex=_t3=_%");
    }

    @FunctionalInterface
    private interface AdminAssertion {
        void verify(AdminFixture fixture) throws Exception;
    }

    @FunctionalInterface
    private interface AdminListAssertion {
        void verify(List<AdminFixture> fixtures) throws Exception;
    }

    private record AdminFixture(String username, String password) {
    }

    private record Csrf(String headerName, String bodyToken, String token, Cookie cookie) {
    }

    private record AuthenticatedClient(MockHttpSession session, Csrf csrf) {
    }

    @TestConfiguration
    static class FixedClockConfiguration {

        @Bean
        @Primary
        CountingPasswordEncoder countingPasswordEncoder() {
            return new CountingPasswordEncoder(new BCryptPasswordEncoder());
        }

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-08-04T12:00:00Z"), ZoneOffset.UTC);
        }
    }

    static final class CountingPasswordEncoder implements PasswordEncoder {

        private final PasswordEncoder delegate;
        private final AtomicInteger matches = new AtomicInteger();

        private CountingPasswordEncoder(PasswordEncoder delegate) {
            this.delegate = delegate;
        }

        @Override
        public String encode(CharSequence rawPassword) {
            return delegate.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            matches.incrementAndGet();
            return delegate.matches(rawPassword, encodedPassword);
        }

        void resetMatches() {
            matches.set(0);
        }

        int matchCount() {
            return matches.get();
        }
    }
}
