package com.ntagging.admin;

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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 通过真实管理员 Session、CSRF 和 MySQL 验证分类与商品管理完整链路。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminCatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void administratorEndpointsRequireAuthenticationAndCsrf() throws Exception {
        withFixture(fixture -> {
            mockMvc.perform(get("/api/admin/categories"))
                    .andExpect(status().isUnauthorized());

            AuthenticatedClient client = login(fixture);
            mockMvc.perform(post("/api/admin/categories")
                            .session(client.session())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(categoryJson(null, fixture.prefix() + " Category", fixture.slug("secured"), 0, false)))
                    .andExpect(status().isForbidden());
        });
    }

    @Test
    void categoryCrudEnforcesUniqueParentPublicationCycleAndReferences() throws Exception {
        withFixture(fixture -> {
            AuthenticatedClient client = login(fixture);
            String rootId = createCategory(client, null, " Root ", fixture.slug("root"), 2, true);
            String alphaId = createCategory(client, null, "Alpha", fixture.slug("alpha"), 1, true);
            String childId = createCategory(client, rootId, "Child", fixture.slug("child"), 0, true);

            mockMvc.perform(get("/api/admin/categories").session(client.session()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").isString());

            // slug 会去空格并转小写；数据库唯一性必须映射为稳定的 409。
            mockMvc.perform(post("/api/admin/categories")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(categoryJson(null, "Duplicate", "  " + fixture.slug("ROOT").toUpperCase() + "  ", 0, false)))
                    .andExpect(status().isConflict());

            // 不能停用仍承载已发布直接子分类的父级，否则公共目录会暴露指向隐藏父级的分类。
            mockMvc.perform(put("/api/admin/categories/{id}", rootId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(categoryJson(null, "Root", fixture.slug("root"), 2, false)))
                    .andExpect(status().isConflict());
            String publicCategories = mockMvc.perform(get("/api/categories"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(publicCategories).contains(fixture.slug("root"), fixture.slug("child"));

            // 根分类改挂到自己的子分类会形成环，必须在 Service 中拒绝。
            mockMvc.perform(put("/api/admin/categories/{id}", rootId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(categoryJson(childId, "Root", fixture.slug("root"), 2, true)))
                    .andExpect(status().isConflict());

            mockMvc.perform(delete("/api/admin/categories/{id}", rootId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token()))
                    .andExpect(status().isConflict());

            // 未发布父级不能承载已发布子分类。
            String draftParentId = createCategory(client, null, "Draft", fixture.slug("draft"), 3, false);
            mockMvc.perform(post("/api/admin/categories")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(categoryJson(draftParentId, "Invalid child", fixture.slug("invalid-child"), 0, true)))
                    .andExpect(status().isBadRequest());

            deleteCategory(client, childId);
            deleteCategory(client, rootId);
            deleteCategory(client, alphaId);
            deleteCategory(client, draftParentId);
        });
    }

    @Test
    void concurrentCrossParentUpdatesAreSerializedAndCannotCommitACycle() throws Exception {
        withFixture(fixture -> {
            AuthenticatedClient firstClient = login(fixture);
            AuthenticatedClient secondClient = login(fixture);
            String firstId = createCategory(firstClient, null, "First", fixture.slug("concurrent-first"), 0, true);
            String secondId = createCategory(firstClient, null, "Second", fixture.slug("concurrent-second"), 0, true);

            CyclicBarrier startBarrier = new CyclicBarrier(2);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                Future<Integer> firstUpdate = executor.submit(() -> {
                    startBarrier.await(10, TimeUnit.SECONDS);
                    return updateCategoryStatus(firstClient, firstId, secondId, "First",
                            fixture.slug("concurrent-first"));
                });
                Future<Integer> secondUpdate = executor.submit(() -> {
                    startBarrier.await(10, TimeUnit.SECONDS);
                    return updateCategoryStatus(secondClient, secondId, firstId, "Second",
                            fixture.slug("concurrent-second"));
                });

                assertThat(List.of(firstUpdate.get(30, TimeUnit.SECONDS), secondUpdate.get(30, TimeUnit.SECONDS)))
                        .containsExactlyInAnyOrder(200, 409);
                Long firstParent = jdbcTemplate.queryForObject(
                        "SELECT parent_id FROM product_categories WHERE id = ?", Long.class, Long.valueOf(firstId));
                Long secondParent = jdbcTemplate.queryForObject(
                        "SELECT parent_id FROM product_categories WHERE id = ?", Long.class, Long.valueOf(secondId));
                assertThat(firstParent != null && firstParent.equals(Long.valueOf(secondId))
                        && secondParent != null && secondParent.equals(Long.valueOf(firstId))).isFalse();
            } finally {
                executor.shutdownNow();
                assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
            }
        });
    }

    @Test
    void productCrudValidatesJsonUrlsFiltersAndKeepsInquiryWhenProductDeleted() throws Exception {
        withFixture(fixture -> {
            AuthenticatedClient client = login(fixture);
            String draftCategoryId = createCategory(
                    client, null, "Draft products", fixture.slug("draft-products"), 0, false);

            Map<String, Object> product = productBody(fixture, draftCategoryId, true);
            mockMvc.perform(post("/api/admin/products")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(product)))
                    .andExpect(status().isBadRequest());

            updateCategory(client, draftCategoryId, null, "Published products",
                    fixture.slug("draft-products"), 0, true);
            String productId = createProduct(client, product);
            Map<String, Object> secondProduct = new LinkedHashMap<>(product);
            secondProduct.put("sku", fixture.prefix() + "_SECOND");
            secondProduct.put("slug", fixture.slug("second-product"));
            createProduct(client, secondProduct);
            Map<String, Object> thirdProduct = new LinkedHashMap<>(product);
            thirdProduct.put("sku", fixture.prefix() + "_THIRD");
            thirdProduct.put("slug", fixture.slug("third-product"));
            createProduct(client, thirdProduct);

            mockMvc.perform(get("/api/admin/products")
                            .session(client.session()).param("categoryId", draftCategoryId)
                            .param("page", "0").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(3))
                    .andExpect(jsonPath("$.totalPages").value(2))
                    .andExpect(jsonPath("$.records.length()").value(2));
            mockMvc.perform(get("/api/admin/products")
                            .session(client.session()).param("categoryId", draftCategoryId)
                            .param("page", "1").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(3))
                    .andExpect(jsonPath("$.records.length()").value(1));

            mockMvc.perform(get("/api/admin/products/{id}", productId).session(client.session()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").isString())
                    .andExpect(jsonPath("$.galleryImages.length()").value(2))
                    .andExpect(jsonPath("$.galleryImages[0]").value("/uploads/images/one.webp"))
                    .andExpect(jsonPath("$.features[0]").value("Durable"))
                    .andExpect(jsonPath("$.specifications.Material").value("PET"));

            mockMvc.perform(get("/api/admin/products")
                            .session(client.session())
                            .param("keyword", fixture.prefix() + "_SKU")
                            .param("categoryId", draftCategoryId)
                            .param("published", "true")
                            .param("size", "20"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.records[0].id").value(productId));

            mockMvc.perform(get("/api/admin/products").session(client.session()).param("size", "101"))
                    .andExpect(status().isBadRequest());

            Map<String, Object> updated = new LinkedHashMap<>(product);
            updated.put("name", "Updated RFID Product");
            updated.put("features", null);
            updated.put("specifications", null);
            mockMvc.perform(put("/api/admin/products/{id}", productId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(updated)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("Updated RFID Product"))
                    .andExpect(jsonPath("$.features.length()").value(0))
                    .andExpect(jsonPath("$.specifications").isEmpty());

            Map<String, Object> duplicate = new LinkedHashMap<>(product);
            duplicate.put("slug", fixture.slug("different"));
            mockMvc.perform(post("/api/admin/products")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(duplicate)))
                    .andExpect(status().isConflict());

            Map<String, Object> unsafe = new LinkedHashMap<>(product);
            unsafe.put("sku", fixture.prefix() + "_UNSAFE");
            unsafe.put("slug", fixture.slug("unsafe"));
            unsafe.put("mainImageUrl", "/uploads/../secret.txt");
            mockMvc.perform(post("/api/admin/products")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(unsafe)))
                    .andExpect(status().isBadRequest());

            Map<String, Object> oversizedUrl = new LinkedHashMap<>(product);
            oversizedUrl.put("sku", fixture.prefix() + "_LONG_URL");
            oversizedUrl.put("slug", fixture.slug("long-url"));
            oversizedUrl.put("mainImageUrl", "https://example.com/" + "a".repeat(2048));
            mockMvc.perform(post("/api/admin/products")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(oversizedUrl)))
                    .andExpect(status().isBadRequest());

            Map<String, Object> encodedTraversal = new LinkedHashMap<>(product);
            encodedTraversal.put("sku", fixture.prefix() + "_ENCODED");
            encodedTraversal.put("slug", fixture.slug("encoded"));
            encodedTraversal.put("mainImageUrl", "/uploads/%2e%2e/secret.txt");
            mockMvc.perform(post("/api/admin/products")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(encodedTraversal)))
                    .andExpect(status().isBadRequest());

            Map<String, Object> tooManyGalleryImages = new LinkedHashMap<>(product);
            tooManyGalleryImages.put("sku", fixture.prefix() + "_GALLERY");
            tooManyGalleryImages.put("slug", fixture.slug("gallery"));
            tooManyGalleryImages.put("galleryImages", java.util.stream.IntStream.range(0, 13)
                    .mapToObj(index -> "/uploads/images/" + index + ".webp").toList());
            mockMvc.perform(post("/api/admin/products")
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(tooManyGalleryImages)))
                    .andExpect(status().isBadRequest());

            String inquiryNumber = "INQ-" + fixture.prefix();
            jdbcTemplate.update("""
                            INSERT INTO inquiries(public_number, product_id, name, company, country, email, message,
                                                  status, created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?, ?, ?, 'NEW', CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                            """, inquiryNumber, Long.valueOf(productId), fixture.prefix(), fixture.prefix(),
                    "US", fixture.prefix() + "@example.com", "Keep after product deletion");

            mockMvc.perform(delete("/api/admin/categories/{id}", draftCategoryId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token()))
                    .andExpect(status().isConflict());

            mockMvc.perform(delete("/api/admin/products/{id}", productId)
                            .session(client.session()).cookie(client.csrf().cookie())
                            .header(client.csrf().headerName(), client.csrf().token()))
                    .andExpect(status().isNoContent());
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM inquiries WHERE public_number = ? AND product_id IS NULL",
                    Integer.class, inquiryNumber)).isEqualTo(1);
        });
    }

    private Map<String, Object> productBody(Fixture fixture, String categoryId, boolean published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("categoryId", categoryId);
        body.put("sku", "  " + fixture.prefix() + "_SKU  ");
        body.put("name", "  RFID Product  ");
        body.put("slug", "  " + fixture.slug("PRODUCT").toUpperCase() + "  ");
        body.put("summary", " Summary ");
        body.put("description", " Description ");
        body.put("mainImageUrl", "https://cdn.example.com/product.webp");
        body.put("galleryImages", List.of(" /uploads/images/one.webp ", "https://cdn.example.com/two.webp"));
        body.put("features", List.of(" Durable ", " Waterproof "));
        body.put("specifications", Map.of(" Material ", " PET "));
        body.put("applications", List.of(" Retail "));
        body.put("documentUrl", "/uploads/documents/spec.pdf");
        body.put("featured", true);
        body.put("sortOrder", 3);
        body.put("published", published);
        body.put("seoTitle", "SEO title");
        body.put("seoDescription", "SEO description");
        return body;
    }

    private String createCategory(
            AuthenticatedClient client, String parentId, String name, String slug, int sortOrder, boolean published)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/categories")
                        .session(client.session()).cookie(client.csrf().cookie())
                        .header(client.csrf().headerName(), client.csrf().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(parentId, name, slug, sortOrder, published)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asText();
    }

    private void updateCategory(
            AuthenticatedClient client, String id, String parentId, String name, String slug,
            int sortOrder, boolean published) throws Exception {
        mockMvc.perform(put("/api/admin/categories/{id}", id)
                        .session(client.session()).cookie(client.csrf().cookie())
                        .header(client.csrf().headerName(), client.csrf().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(parentId, name, slug, sortOrder, published)))
                .andExpect(status().isOk());
    }

    private int updateCategoryStatus(
            AuthenticatedClient client, String id, String parentId, String name, String slug) throws Exception {
        return mockMvc.perform(put("/api/admin/categories/{id}", id)
                        .session(client.session()).cookie(client.csrf().cookie())
                        .header(client.csrf().headerName(), client.csrf().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(categoryJson(parentId, name, slug, 0, true)))
                .andReturn().getResponse().getStatus();
    }

    private void deleteCategory(AuthenticatedClient client, String id) throws Exception {
        mockMvc.perform(delete("/api/admin/categories/{id}", id)
                        .session(client.session()).cookie(client.csrf().cookie())
                        .header(client.csrf().headerName(), client.csrf().token()))
                .andExpect(status().isNoContent());
    }

    private String createProduct(AuthenticatedClient client, Map<String, Object> body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/products")
                        .session(client.session()).cookie(client.csrf().cookie())
                        .header(client.csrf().headerName(), client.csrf().token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asText();
    }

    private String categoryJson(String parentId, String name, String slug, int sortOrder, boolean published)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("parentId", parentId);
        body.put("name", name);
        body.put("slug", slug);
        body.put("sortOrder", sortOrder);
        body.put("published", published);
        return objectMapper.writeValueAsString(body);
    }

    private AuthenticatedClient login(Fixture fixture) throws Exception {
        Csrf csrf = csrf();
        MvcResult result = mockMvc.perform(post("/api/admin/auth/login")
                        .cookie(csrf.cookie()).header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("username", fixture.username(), "password", fixture.password()))))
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
        return new Csrf(body.path("headerName").asText(), body.path("token").asText(), cookie);
    }

    private void withFixture(FixtureAssertion assertion) throws Exception {
        String token = UUID.randomUUID().toString().replace("-", "");
        Fixture fixture = new Fixture("codex_t4_" + token, "codex-t4-" + token,
                "Admin-Secret-74!", "codex_t4_" + token);
        try {
            jdbcTemplate.update("""
                            INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                            VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                            """, fixture.username(), passwordEncoder.encode(fixture.password()));
            assertion.verify(fixture);
        } finally {
            cleanupAndAssertNoResidue(fixture);
        }
    }

    private void cleanupAndAssertNoResidue(Fixture fixture) {
        String inquiryPattern = escapeLike("INQ-" + fixture.prefix()) + "%";
        String productPattern = escapeLike(fixture.prefix()) + "%";
        String categoryPattern = escapeLike(fixture.slugPrefix()) + "%";
        jdbcTemplate.update("DELETE FROM inquiries WHERE public_number LIKE ? ESCAPE '='", inquiryPattern);
        jdbcTemplate.update("DELETE FROM products WHERE sku LIKE ? ESCAPE '='", productPattern);
        // RED 阶段若两个并发更新都提交形成环，先精确解除本 fixture 的父引用才能安全清理。
        jdbcTemplate.update("UPDATE product_categories SET parent_id = NULL WHERE slug LIKE ? ESCAPE '='", categoryPattern);
        jdbcTemplate.update("DELETE FROM product_categories WHERE slug LIKE ? ESCAPE '='", categoryPattern);
        jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", fixture.username());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM inquiries WHERE public_number LIKE ? ESCAPE '='", Integer.class,
                inquiryPattern)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE sku LIKE ? ESCAPE '='", Integer.class,
                productPattern)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_categories WHERE slug LIKE ? ESCAPE '='", Integer.class,
                categoryPattern)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, fixture.username())).isZero();
    }

    private String escapeLike(String value) {
        return value.replace("=", "==").replace("%", "=%").replace("_", "=_");
    }

    @FunctionalInterface
    private interface FixtureAssertion {
        void verify(Fixture fixture) throws Exception;
    }

    private record Fixture(String prefix, String slugPrefix, String password, String username) {
        String slug(String suffix) {
            return slugPrefix + "-" + suffix.toLowerCase();
        }
    }

    private record Csrf(String headerName, String token, Cookie cookie) {
    }

    private record AuthenticatedClient(MockHttpSession session, Csrf csrf) {
    }
}
