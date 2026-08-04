package com.ntagging.inquiry;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 通过公共入口、后台真实 Session 与 MySQL 验证询盘提交、处理、检索和 CSV。 */
@SpringBootTest(properties = {
        "TRUSTED_PROXY_CIDRS=127.0.0.0/8",
        "ntagging.inquiry.export-page-size=2"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InquiryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void publicSubmissionValidatesVisibleProductFieldsAndHoneypotWithoutCsrf() throws Exception {
        withFixture(fixture -> {
            MvcResult result = submit(fixture, fixture.visibleProductId(), "", fixture.name(), "127.4.1.1")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.publicNumber").value(org.hamcrest.Matchers.startsWith("INQ-")))
                    .andExpect(jsonPath("$.message").value("Thank you. We will contact you shortly."))
                    .andReturn();
            String publicNumber = objectMapper.readTree(result.getResponse().getContentAsString())
                    .path("publicNumber").asText();
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM inquiries WHERE public_number = ? AND product_id = ?",
                    Integer.class, publicNumber, fixture.visibleProductId())).isEqualTo(1);

            submit(fixture, fixture.draftProductId(), "", fixture.prefix() + " hidden", "127.4.1.2")
                    .andExpect(status().isBadRequest());
            submit(fixture, "999999999999", "", fixture.prefix() + " missing", "127.4.1.3")
                    .andExpect(status().isBadRequest());

            Map<String, Object> invalid = inquiryBody(fixture, null, "", fixture.prefix() + " invalid");
            invalid.put("email", "not-an-email");
            invalid.put("message", "x".repeat(5001));
            mockMvc.perform(post("/api/inquiries")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(invalid)))
                    .andExpect(status().isBadRequest());

            int before = countInquiries(fixture);
            submit(fixture, (Long) null, "https://spam.example", fixture.prefix() + " bot", "127.4.1.4")
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.publicNumber").value(org.hamcrest.Matchers.startsWith("INQ-")));
            assertThat(countInquiries(fixture)).isEqualTo(before);
        });
    }

    @Test
    void publicRateLimitCountsOnlyFiveSuccessfulPersistentRequestsPerRemoteAddress() throws Exception {
        withFixture(fixture -> {
            String remoteAddress = "127.4.2." + (Math.abs(fixture.prefix().hashCode()) % 200 + 10);
            submit(fixture, (Long) null, "https://bot.example", fixture.prefix() + " bot", remoteAddress)
                    .andExpect(status().isCreated());
            Map<String, Object> invalid = inquiryBody(
                    fixture, null, "", fixture.prefix() + " invalid before limit");
            invalid.put("email", "invalid-email");
            mockMvc.perform(post("/api/inquiries")
                            .with(request -> {
                                request.setRemoteAddr(remoteAddress);
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(invalid)))
                    .andExpect(status().isBadRequest());
            for (int attempt = 0; attempt < 5; attempt++) {
                submit(fixture, (Long) null, "", fixture.prefix() + " limited " + attempt, remoteAddress)
                        .andExpect(status().isCreated());
            }
            submit(fixture, (Long) null, "", fixture.prefix() + " limited sixth", remoteAddress)
                    .andExpect(status().isTooManyRequests());
            assertThat(countInquiries(fixture)).isEqualTo(5);
        });
    }

    @Test
    void trustedProxySeparatesInquiryRateLimitsByResolvedVisitorAddress() throws Exception {
        withFixture(fixture -> {
            String proxyAddress = "127.4.4.1";
            for (int attempt = 0; attempt < 5; attempt++) {
                submitForwarded(fixture, fixture.prefix() + " visitor-a-" + attempt,
                        proxyAddress, "198.51.100.141").andExpect(status().isCreated());
            }
            submitForwarded(fixture, fixture.prefix() + " visitor-b",
                    proxyAddress, "198.51.100.142").andExpect(status().isCreated());
            submitForwarded(fixture, fixture.prefix() + " visitor-a-sixth",
                    proxyAddress, "198.51.100.141").andExpect(status().isTooManyRequests());
            assertThat(countInquiries(fixture)).isEqualTo(6);
        });
    }

    @Test
    void administratorUpdatesSearchesLiteralKeywordAndExportsFormulaSafeCsv() throws Exception {
        withFixture(fixture -> {
            submit(fixture, fixture.visibleProductId(), "", fixture.literalName(), "127.4.3.1")
                    .andExpect(status().isCreated());
            submit(fixture, fixture.visibleProductId(), "", fixture.decoyName(), "127.4.3.2")
                    .andExpect(status().isCreated());
            Long inquiryId = jdbcTemplate.queryForObject(
                    "SELECT id FROM inquiries WHERE name = ?", Long.class, fixture.literalName());

            AuthenticatedClient client = login(fixture);
            mockMvc.perform(put("/api/admin/inquiries/{id}", inquiryId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    Map.of("status", "QUOTED", "internalNotes", "@danger"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("QUOTED"));

            mockMvc.perform(put("/api/admin/inquiries/{id}", inquiryId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    Map.of("status", "UNKNOWN", "internalNotes", "notes"))))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(put("/api/admin/inquiries/{id}", inquiryId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(
                                    Map.of("status", "CLOSED", "internalNotes", "x".repeat(5001)))))
                    .andExpect(status().isBadRequest());

            mockMvc.perform(get("/api/admin/inquiries")
                            .session(client.session())
                            .param("status", "QUOTED")
                            .param("keyword", fixture.literalNeedle()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.records[0].id").value(inquiryId.toString()));

            MvcResult csvResult = mockMvc.perform(get("/api/admin/inquiries/export.csv")
                            .session(client.session()).param("status", "QUOTED"))
                    .andExpect(status().isOk())
                    .andReturn();
            String csv = csvResult.getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(csv)
                    .contains("publicNumber", "RFID Product", "Hello, \"\"RFID\"\"")
                    .contains("'=CMD", "'@danger")
                    .doesNotContain("\"=CMD", "\"@danger");

            mockMvc.perform(get("/api/admin/inquiries/export.csv"))
                    .andExpect(status().isUnauthorized());
        });
    }

    @Test
    void csvExportStreamsStableFilteredPagesIncludingFinalPartialPage() throws Exception {
        withFixture(fixture -> {
            String remotePrefix = "127.4.5.";
            for (int index = 0; index < 6; index++) {
                submit(fixture, fixture.visibleProductId(), "", fixture.prefix() + " stream-" + index,
                        remotePrefix + (index + 10)).andExpect(status().isCreated());
            }

            // 每两个相邻询盘共享 created_at，借此同时锁定 createdAt DESC、id DESC 的稳定翻页顺序。
            for (int index = 0; index < 6; index++) {
                jdbcTemplate.update("UPDATE inquiries SET created_at = ? WHERE name = ?",
                        "2026-08-05 00:0" + (index / 2) + ":00.000000",
                        fixture.prefix() + " stream-" + index);
            }
            jdbcTemplate.update("UPDATE inquiries SET status = 'QUOTED' WHERE name = ?",
                    fixture.prefix() + " stream-5");

            AuthenticatedClient client = login(fixture);
            MvcResult result = mockMvc.perform(get("/api/admin/inquiries/export.csv")
                            .session(client.session())
                            .param("status", "NEW")
                            .param("keyword", fixture.prefix() + " stream"))
                    .andExpect(status().isOk())
                    .andReturn();
            String csv = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

            int previousPosition = -1;
            for (int index : new int[]{4, 3, 2, 1, 0}) {
                String expectedName = fixture.prefix() + " stream-" + index;
                int position = csv.indexOf(expectedName);
                assertThat(position).as(expectedName + " must occur exactly once in stable order")
                        .isGreaterThan(previousPosition);
                assertThat(csv.indexOf(expectedName, position + 1)).isEqualTo(-1);
                previousPosition = position;
            }
            assertThat(csv).doesNotContain(fixture.prefix() + " stream-5");
        });
    }

    private org.springframework.test.web.servlet.ResultActions submit(
            Fixture fixture, Long productId, String website, String name, String remoteAddress) throws Exception {
        return submit(fixture, productId == null ? null : productId.toString(), website, name, remoteAddress);
    }

    private org.springframework.test.web.servlet.ResultActions submitForwarded(
            Fixture fixture, String name, String remoteAddress, String forwardedFor) throws Exception {
        return mockMvc.perform(post("/api/inquiries")
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    request.addHeader("X-Forwarded-For", forwardedFor);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inquiryBody(fixture, null, "", name))));
    }

    private org.springframework.test.web.servlet.ResultActions submit(
            Fixture fixture, String productId, String website, String name, String remoteAddress) throws Exception {
        return mockMvc.perform(post("/api/inquiries")
                .with(request -> {
                    request.setRemoteAddr(remoteAddress);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(inquiryBody(fixture, productId, website, name))));
    }

    private Map<String, Object> inquiryBody(Fixture fixture, String productId, String website, String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("productId", productId);
        body.put("name", name);
        body.put("company", "=CMD");
        body.put("country", "United States");
        body.put("email", fixture.prefix() + "@example.com");
        body.put("phone", "+1 555 0100");
        body.put("quantity", "1000");
        body.put("message", "Hello, \"RFID\"");
        body.put("website", website);
        return body;
    }

    private AuthenticatedClient login(Fixture fixture) throws Exception {
        Csrf csrf = csrf();
        MvcResult result = mockMvc.perform(post("/api/admin/auth/login")
                        .cookie(csrf.cookie()).header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", fixture.username(), "password", fixture.password()))))
                .andExpect(status().isOk()).andReturn();
        return new AuthenticatedClient((MockHttpSession) result.getRequest().getSession(false), csrf);
    }

    private Csrf csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        return new Csrf(body.path("headerName").asText(), body.path("token").asText(), cookie);
    }

    private void withFixture(FixtureAssertion assertion) throws Exception {
        String token = UUID.randomUUID().toString().replace("-", "");
        String prefix = "codex_t4_" + token;
        Fixture fixture = null;
        try {
            String slugPrefix = "codex-t4-" + token;
            String username = prefix;
            String password = "Inquiry-Secret-83!";
            jdbcTemplate.update("""
                            INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                            VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                            """, username, passwordEncoder.encode(password));
            long categoryId = insertCategory(slugPrefix + "-category", true);
            long visibleProductId = insertProduct(categoryId, prefix + "_VISIBLE", slugPrefix + "-visible", true);
            long draftProductId = insertProduct(categoryId, prefix + "_DRAFT", slugPrefix + "-draft", false);
            fixture = new Fixture(prefix, slugPrefix, username, password, visibleProductId, draftProductId,
                    prefix + " Literal%_!Needle", prefix + " LiteralABCX!Needle", "Literal%_!Needle");
            assertion.verify(fixture);
        } finally {
            cleanupAndAssertNoResidue(prefix, fixture == null ? prefix : fixture.username());
        }
    }

    private long insertCategory(String slug, boolean published) {
        jdbcTemplate.update("""
                        INSERT INTO product_categories(name, slug, sort_order, published, created_at, updated_at)
                        VALUES (?, ?, 0, ?, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                        """, slug, slug, published);
        return jdbcTemplate.queryForObject("SELECT id FROM product_categories WHERE slug = ?", Long.class, slug);
    }

    private long insertProduct(long categoryId, String sku, String slug, boolean published) {
        jdbcTemplate.update("""
                        INSERT INTO products(category_id, sku, name, slug, gallery_images, features, specifications,
                                             applications, featured, sort_order, published, created_at, updated_at)
                        VALUES (?, ?, 'RFID Product', ?, CAST('[]' AS JSON), CAST('[]' AS JSON), CAST('{}' AS JSON),
                                CAST('[]' AS JSON), FALSE, 0, ?, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                        """, categoryId, sku, slug, published);
        return jdbcTemplate.queryForObject("SELECT id FROM products WHERE sku = ?", Long.class, sku);
    }

    private int countInquiries(Fixture fixture) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inquiries WHERE name LIKE ? ESCAPE '='", Integer.class,
                escapeLike(fixture.prefix()) + "%");
    }

    private void cleanupAndAssertNoResidue(String prefix, String username) {
        String businessPattern = escapeLike(prefix) + "%";
        String categoryPattern = escapeLike(prefix.replace('_', '-')) + "%";
        jdbcTemplate.update("DELETE FROM inquiries WHERE name LIKE ? ESCAPE '='", businessPattern);
        jdbcTemplate.update("DELETE FROM products WHERE sku LIKE ? ESCAPE '='", businessPattern);
        jdbcTemplate.update("DELETE FROM product_categories WHERE slug LIKE ? ESCAPE '='", categoryPattern);
        jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inquiries WHERE name LIKE ? ESCAPE '='", Integer.class,
                businessPattern)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE sku LIKE ? ESCAPE '='", Integer.class,
                businessPattern)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username)).isZero();
    }

    private String escapeLike(String value) {
        return value.replace("=", "==").replace("%", "=%").replace("_", "=_");
    }

    @FunctionalInterface
    private interface FixtureAssertion {
        void verify(Fixture fixture) throws Exception;
    }

    private record Fixture(
            String prefix, String slugPrefix, String username, String password,
            Long visibleProductId, Long draftProductId,
            String literalName, String decoyName, String literalNeedle) {
        String name() {
            return prefix + " Buyer";
        }
    }

    private record Csrf(String headerName, String token, Cookie cookie) {
    }

    private record AuthenticatedClient(MockHttpSession session, Csrf csrf) {
    }
}
