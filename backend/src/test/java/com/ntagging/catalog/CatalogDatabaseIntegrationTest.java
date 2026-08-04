package com.ntagging.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 通过真实 HTTP 入口和真实 MySQL 表验证公共目录的完整调用链。
 *
 * <p>测试数据全部带独立随机前缀，并在 finally 中按外键顺序精确删除。
 * 即使断言失败，也不会清理共享库中的既有或其他并行任务数据。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogDatabaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * 显式依赖业务控制器，使 TDD 的 RED 阶段在业务能力尚不存在时产生编译失败。
     */
    @Autowired
    private CatalogController catalogController;

    @Test
    void categoriesOnlyExposePublishedRowsInConfiguredOrder() throws Exception {
        withFixture(fixture -> {
            assertThat(catalogController).isNotNull();

            String response = mockMvc.perform(get("/api/categories").accept(MediaType.APPLICATION_JSON))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();

            ArrayNode matchingCategories = objectMapper.createArrayNode();
            objectMapper.readTree(response).forEach(node -> {
                if (node.path("slug").asText().startsWith(fixture.prefix())) {
                    matchingCategories.add(node);
                }
            });

            assertThat(matchingCategories).hasSize(2);
            assertThat(matchingCategories.get(0).path("slug").asText()).isEqualTo(fixture.alphaCategorySlug());
            assertThat(matchingCategories.get(1).path("slug").asText()).isEqualTo(fixture.primaryCategorySlug());
            assertThat(matchingCategories.toString()).doesNotContain(fixture.disabledCategorySlug());
            assertThat(matchingCategories.get(0).path("id").isTextual()).isTrue();
        });
    }

    @Test
    void productListSupportsFiltersPaginationLimitsAndBusinessSort() throws Exception {
        withFixture(fixture -> {
            String categoryResponse = mockMvc.perform(get("/api/products")
                            .param("category", fixture.primaryCategorySlug()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(12))
                    .andReturn().getResponse().getContentAsString();

            JsonNode categoryPage = objectMapper.readTree(categoryResponse);
            assertThat(categoryPage.fieldNames()).toIterable()
                    .containsExactlyInAnyOrder("records", "total", "page", "size", "totalPages");
            assertThat(categoryPage.path("total").asLong()).isEqualTo(5);
            assertThat(categoryPage.path("records").get(0).path("slug").asText())
                    .isEqualTo(fixture.featuredProductSlug());
            assertThat(categoryPage.path("records").get(1).path("slug").asText())
                    .isEqualTo(fixture.newerProductSlug());
            assertThat(categoryPage.path("records").get(2).path("slug").asText())
                    .isEqualTo(fixture.olderProductSlug());
            assertThat(categoryPage.path("records").get(3).path("slug").asText())
                    .isEqualTo(fixture.tieNewerProductSlug());
            assertThat(categoryPage.path("records").get(4).path("slug").asText())
                    .isEqualTo(fixture.tieOlderProductSlug());
            assertThat(categoryPage.path("records").get(0).path("id").isTextual()).isTrue();
            assertThat(categoryPage.path("records").get(0).path("categoryId").isTextual()).isTrue();

            mockMvc.perform(get("/api/products").param("keyword", fixture.keywordByName()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.records[0].slug").value(fixture.featuredProductSlug()));
            mockMvc.perform(get("/api/products").param("keyword", fixture.keywordBySku()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1));
            mockMvc.perform(get("/api/products").param("keyword", fixture.keywordBySummary()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1));
            mockMvc.perform(get("/api/products").param("keyword", fixture.literalLikeKeyword()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.records[0].slug").value(fixture.literalLikeProductSlug()));

            mockMvc.perform(get("/api/products").param("application", fixture.application()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.records[0].slug").value(fixture.featuredProductSlug()));
            mockMvc.perform(get("/api/products").param("application", "Tail"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(0));

            mockMvc.perform(get("/api/products").param("page", "0").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(2))
                    .andExpect(jsonPath("$.records.length()").value(2));
            mockMvc.perform(get("/api/products").param("size", "49"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/products").param("size", "0"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/products").param("page", "-1"))
                    .andExpect(status().isBadRequest());

            // 使用停用分类的唯一 slug 精确查询，避免默认第一页恰好未出现该商品造成假阳性。
            mockMvc.perform(get("/api/products").param("category", fixture.disabledCategorySlug()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(0));

            String allVisible = mockMvc.perform(get("/api/products"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(allVisible)
                    .doesNotContain(fixture.draftProductSlug())
                    .doesNotContain(fixture.disabledCategoryProductSlug());
        });
    }

    @Test
    void errorDispatcherRemainsAnonymousButOrdinaryProtectedPathsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/error")
                        .with(request -> {
                            request.setDispatcherType(DispatcherType.ERROR);
                            return request;
                        })
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/api/private"))
                .andExpect(status().isNotFound());

        // 只放行 ERROR 二次分派；普通 REQUEST 访问 /error 或其它未授权路径仍必须认证。
        mockMvc.perform(get("/error"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/private"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void productDetailHidesDraftMissingAndDisabledCategoryProducts() throws Exception {
        withFixture(fixture -> {
            mockMvc.perform(get("/api/products/{slug}", fixture.featuredProductSlug()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.slug").value(fixture.featuredProductSlug()))
                    .andExpect(jsonPath("$.id").isString())
                    .andExpect(jsonPath("$.categoryId").isString())
                    .andExpect(jsonPath("$.applications[0]").value(fixture.application()));

            mockMvc.perform(get("/api/products/{slug}", fixture.draftProductSlug()))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/products/{slug}", fixture.disabledCategoryProductSlug()))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/products/{slug}", fixture.prefix() + "_missing"))
                    .andExpect(status().isNotFound());
        });
    }

    private void withFixture(FixtureAssertion assertion) throws Exception {
        String prefix = "codex_t2_" + UUID.randomUUID();
        try {
            Fixture fixture = insertFixture(prefix);
            assertion.verify(fixture);
        } finally {
            cleanupAndAssertNoResidue(prefix);
        }
    }

    private Fixture insertFixture(String prefix) {
        long alphaCategoryId = insertCategory(prefix + "_cat_alpha", prefix + " Alpha", 1, true, null);
        long primaryCategoryId = insertCategory(prefix + "_cat_primary", prefix + " Primary", 2, true, null);
        long disabledCategoryId = insertCategory(prefix + "_cat_disabled", prefix + " Disabled", 3, false, null);

        Instant baseTime = Instant.parse("2026-08-04T00:00:00Z");
        String application = prefix + "_Retail";
        String featuredSlug = prefix + "_product_featured";
        String newerSlug = prefix + "_product_newer";
        String olderSlug = prefix + "_product_older";
        String draftSlug = prefix + "_product_draft";
        String disabledProductSlug = prefix + "_product_disabled_category";
        String tieOlderSlug = prefix + "_product_tie_older";
        String tieNewerSlug = prefix + "_product_tie_newer";
        String literalLikeSlug = prefix + "_product_literal_like";
        String nameKeyword = prefix + "_NameNeedle";
        String skuKeyword = prefix + "_SkuNeedle";
        String summaryKeyword = prefix + "_SummaryNeedle";
        String literalLikeKeyword = prefix + "_Literal%_!Needle";

        insertProduct(primaryCategoryId, prefix + "_SKU_FEATURED", nameKeyword, featuredSlug,
                "Featured summary", "[\"" + application + "\",\"Logistics\"]", true, 20, true,
                baseTime.plusSeconds(10));
        insertProduct(primaryCategoryId, skuKeyword, prefix + " Newer", newerSlug,
                "Newer summary", "[\"Industrial\"]", false, 1, true, baseTime.plusSeconds(30));
        insertProduct(primaryCategoryId, prefix + "_SKU_OLDER", prefix + " Older", olderSlug,
                summaryKeyword, "[\"Industrial\"]", false, 1, true, baseTime.plusSeconds(20));
        insertProduct(primaryCategoryId, prefix + "_SKU_TIE_OLDER", prefix + " Tie Older", tieOlderSlug,
                "Tie summary", "[\"Industrial\"]", false, 2, true, baseTime.plusSeconds(60));
        insertProduct(primaryCategoryId, prefix + "_SKU_TIE_NEWER", prefix + " Tie Newer", tieNewerSlug,
                "Tie summary", "[\"Industrial\"]", false, 2, true, baseTime.plusSeconds(60));
        insertProduct(primaryCategoryId, prefix + "_SKU_DRAFT", prefix + " Draft", draftSlug,
                "Draft summary", "[\"Retail\"]", false, 0, false, baseTime.plusSeconds(40));
        insertProduct(disabledCategoryId, prefix + "_SKU_DISABLED", prefix + " Hidden", disabledProductSlug,
                "Disabled category summary", "[\"Retail\"]", true, 0, true, baseTime.plusSeconds(50));
        insertProduct(alphaCategoryId, prefix + "_SKU_LITERAL", literalLikeKeyword, literalLikeSlug,
                "Literal LIKE summary", "[\"Industrial\"]", false, 0, true, baseTime.plusSeconds(70));
        insertProduct(alphaCategoryId, prefix + "_SKU_DECOY", prefix + "_LiteralABCX!Needle",
                prefix + "_product_like_decoy", "LIKE decoy summary", "[\"Industrial\"]",
                false, 0, true, baseTime.plusSeconds(80));

        return new Fixture(prefix, prefix + "_cat_alpha", prefix + "_cat_primary", prefix + "_cat_disabled",
                featuredSlug, newerSlug, olderSlug, tieOlderSlug, tieNewerSlug, draftSlug, disabledProductSlug,
                nameKeyword, skuKeyword, summaryKeyword, literalLikeKeyword, literalLikeSlug, application);
    }

    private long insertCategory(String slug, String name, int sortOrder, boolean published, Long parentId) {
        jdbcTemplate.update("""
                        INSERT INTO product_categories(parent_id, name, slug, sort_order, published, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                        """, parentId, name, slug, sortOrder, published);
        return jdbcTemplate.queryForObject("SELECT id FROM product_categories WHERE slug = ?", Long.class, slug);
    }

    private void insertProduct(long categoryId, String sku, String name, String slug, String summary,
                               String applications, boolean featured, int sortOrder, boolean published,
                               Instant createdAt) {
        jdbcTemplate.update("""
                        INSERT INTO products(
                            category_id, sku, name, slug, summary, description, main_image_url,
                            gallery_images, features, specifications, applications, document_url,
                            featured, sort_order, published, seo_title, seo_description, created_at, updated_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON), CAST(? AS JSON), CAST(? AS JSON),
                                  CAST(? AS JSON), ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                categoryId, sku, name, slug, summary, "Product description", "/images/test.webp",
                "[]", "[]", "{}", applications, "/documents/test.pdf",
                featured, sortOrder, published, name, summary,
                Timestamp.from(createdAt), Timestamp.from(createdAt));
    }

    private void cleanupAndAssertNoResidue(String prefix) {
        // 固定前缀含下划线，必须先转义 LIKE 通配符，确保删除条件只命中本次随机前缀。
        String escapedPrefixPattern = escapeLikePattern(prefix) + "%";
        // 先删子表，再删父表；显式 ESCAPE 字符保证不会触碰共享库中的近似前缀数据。
        jdbcTemplate.update("DELETE FROM products WHERE slug LIKE ? ESCAPE '='", escapedPrefixPattern);
        jdbcTemplate.update("DELETE FROM product_categories WHERE slug LIKE ? ESCAPE '='", escapedPrefixPattern);

        Integer productCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM products WHERE slug LIKE ? ESCAPE '='", Integer.class, escapedPrefixPattern);
        Integer categoryCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_categories WHERE slug LIKE ? ESCAPE '='",
                Integer.class, escapedPrefixPattern);
        assertThat(productCount).isZero();
        assertThat(categoryCount).isZero();
    }

    private String escapeLikePattern(String value) {
        // 转义符本身必须最先处理，避免后续替换产生的转义字符再次被转义。
        return value.replace("=", "==")
                .replace("%", "=%")
                .replace("_", "=_");
    }

    @FunctionalInterface
    private interface FixtureAssertion {
        void verify(Fixture fixture) throws Exception;
    }

    private record Fixture(
            String prefix,
            String alphaCategorySlug,
            String primaryCategorySlug,
            String disabledCategorySlug,
            String featuredProductSlug,
            String newerProductSlug,
            String olderProductSlug,
            String tieOlderProductSlug,
            String tieNewerProductSlug,
            String draftProductSlug,
            String disabledCategoryProductSlug,
            String keywordByName,
            String keywordBySku,
            String keywordBySummary,
            String literalLikeKeyword,
            String literalLikeProductSlug,
            String application
    ) {
    }
}
