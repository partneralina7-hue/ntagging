package com.ntagging.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 通过真实 Session、认证服务、Repository 与授权 MySQL 验证最终安全加固。 */
@SpringBootTest(properties = "TRUSTED_PROXY_CIDRS=127.0.0.0/8")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FinalSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CountingPasswordEncoder passwordEncoder;

    @Test
    void seventyThreeByteAndOversizedUsernameFailBeforeBcryptWhileSeventyTwoBytePasswordSucceeds()
            throws Exception {
        String username = finalPrefix();
        String exactSeventyTwo = "Aa1!" + "x".repeat(68);
        try {
            insertAdmin(username, exactSeventyTwo);
            passwordEncoder.resetMatches();

            performLogin(username, exactSeventyTwo + "x", "127.6.1.1", "198.51.100.161")
                    .andExpect(status().isUnauthorized());
            performLogin("u".repeat(101), exactSeventyTwo, "127.6.1.2", "198.51.100.162")
                    .andExpect(status().isUnauthorized());
            assertThat(passwordEncoder.matchCount())
                    .as("不支持的登录输入不得进入 BCrypt")
                    .isZero();

            performLogin(username, exactSeventyTwo, "127.6.1.3", "198.51.100.163")
                    .andExpect(status().isOk());
            assertThat(passwordEncoder.matchCount()).isEqualTo(1);
        } finally {
            cleanupAdmin(username);
        }
    }

    @Test
    void resolvedVisitorAddressBlocksThirtyFirstRandomUsernameBeforeBcryptAcrossProxyPeers() throws Exception {
        String prefix = finalPrefix();
        String visitorAddress = "198.51.100.171";
        passwordEncoder.resetMatches();

        for (int attempt = 0; attempt < 30; attempt++) {
            performLogin(prefix + "-" + attempt, "Wrong-Secret-42!",
                    "127.6.2." + (attempt + 1), visitorAddress)
                    .andExpect(status().isUnauthorized());
        }
        assertThat(passwordEncoder.matchCount()).isEqualTo(30);
        performLogin(prefix + "-thirty-first", "Wrong-Secret-42!", "127.6.2.40", visitorAddress)
                .andExpect(status().isTooManyRequests());
        assertThat(passwordEncoder.matchCount())
                .as("地址级第 31 次必须在 BCrypt 前被拒绝")
                .isEqualTo(30);
    }

    @Test
    void successfulLoginClearsResolvedAddressFailureWindow() throws Exception {
        String username = finalPrefix();
        String password = "Valid-Final-Secret-42!";
        String visitorAddress = "198.51.100.181";
        try {
            insertAdmin(username, password);
            for (int attempt = 0; attempt < 29; attempt++) {
                performLogin(username + "-random-" + attempt, "Wrong-Secret-42!",
                        "127.6.3." + (attempt + 1), visitorAddress)
                        .andExpect(status().isUnauthorized());
            }

            performLogin(username, password, "127.6.3.40", visitorAddress)
                    .andExpect(status().isOk());
            // 若成功只清用户名窗口而未清地址窗口，这一次会成为地址级第 31 次并返回 429。
            performLogin(username + "-after-success", "Wrong-Secret-42!", "127.6.3.41", visitorAddress)
                    .andExpect(status().isUnauthorized());
        } finally {
            cleanupAdmin(username);
        }
    }

    private org.springframework.test.web.servlet.ResultActions performLogin(
            String username, String password, String remoteAddress, String forwardedFor) throws Exception {
        Csrf csrf = csrf();
        return mockMvc.perform(post("/api/admin/auth/login")
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    request.addHeader("X-Forwarded-For", forwardedFor);
                    return request;
                })
                .cookie(csrf.cookie())
                .header(csrf.headerName(), csrf.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))));
    }

    private Csrf csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new Csrf(body.path("headerName").asText(), body.path("token").asText(),
                result.getResponse().getCookie("XSRF-TOKEN"));
    }

    private void insertAdmin(String username, String password) {
        jdbcTemplate.update("""
                        INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                        VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                        """, username, passwordEncoder.encode(password));
    }

    private void cleanupAdmin(String username) {
        jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username)).isZero();
    }

    private String finalPrefix() {
        return "codex_final_" + UUID.randomUUID().toString().replace("-", "");
    }

    private record Csrf(String headerName, String token, Cookie cookie) {
    }

    @TestConfiguration
    static class PasswordEncoderConfiguration {

        @Bean
        @Primary
        CountingPasswordEncoder countingPasswordEncoder() {
            return new CountingPasswordEncoder(new BCryptPasswordEncoder());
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

        private void resetMatches() {
            matches.set(0);
        }

        private int matchCount() {
            return matches.get();
        }
    }
}
