package com.ntagging.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** 使用真实嵌入式 Servlet 容器验证 JSESSIONID 响应属性，而不是只检查配置绑定值。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AdminSessionCookieIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void successfulLoginEmitsSecureHttpOnlySameSiteSessionCookie() throws Exception {
        String username = "codex_t3_" + UUID.randomUUID();
        String password = "Cookie-Probe-Secret-69!";
        try {
            jdbcTemplate.update("""
                            INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                            VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                            """, username, passwordEncoder.encode(password));

            HttpClient client = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();
            HttpResponse<String> csrfResponse = client.send(
                    HttpRequest.newBuilder(uri("/api/admin/auth/csrf")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(csrfResponse.statusCode()).isEqualTo(200);

            String csrfCookieHeader = findSetCookie(csrfResponse, "XSRF-TOKEN");
            String csrfCookieValue = cookieValue(csrfCookieHeader);
            JsonNode csrfBody = objectMapper.readTree(csrfResponse.body());
            String loginBody = objectMapper.writeValueAsString(
                    Map.of("username", username, "password", password));

            HttpResponse<String> loginResponse = client.send(
                    HttpRequest.newBuilder(uri("/api/admin/auth/login"))
                            .header(HttpHeaders.CONTENT_TYPE, "application/json")
                            .header(HttpHeaders.COOKIE, "XSRF-TOKEN=" + csrfCookieValue)
                            .header(csrfBody.path("headerName").asText(), csrfCookieValue)
                            .POST(HttpRequest.BodyPublishers.ofString(loginBody))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(loginResponse.statusCode()).isEqualTo(200);

            String sessionCookie = findSetCookie(loginResponse, "JSESSIONID");
            String normalized = sessionCookie.toLowerCase(Locale.ROOT);
            assertThat(normalized).contains("; httponly", "; secure", "; samesite=lax");
        } finally {
            jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username);
            assertThat(count).isZero();
        }
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private String findSetCookie(HttpResponse<?> response, String cookieName) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.regionMatches(true, 0, cookieName + "=", 0, cookieName.length() + 1))
                .findFirst()
                .orElseThrow(() -> new AssertionError(cookieName + " Set-Cookie header was not emitted."));
    }

    private String cookieValue(String setCookieHeader) {
        int equals = setCookieHeader.indexOf('=');
        int semicolon = setCookieHeader.indexOf(';', equals + 1);
        return setCookieHeader.substring(equals + 1, semicolon < 0 ? setCookieHeader.length() : semicolon);
    }
}
