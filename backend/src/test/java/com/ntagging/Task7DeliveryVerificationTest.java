package com.ntagging;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 最终交付门禁只读核验已批准表集合、各任务唯一前缀和上传测试目录均无残留。 */
@SpringBootTest
@ActiveProfiles("test")
class Task7DeliveryVerificationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void schemaAndAllKnownTestPrefixesHaveZeroResidue() {
        List<String> tables = jdbcTemplate.queryForList("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                        """, String.class);
        assertThat(tables).containsExactlyInAnyOrder(
                "admin_users", "flyway_schema_history", "inquiries", "product_categories", "products");

        assertThat(count("admin_users", "username", "codex=_t%")) .isZero();
        assertThat(count("product_categories", "slug", "codex%")) .isZero();
        assertThat(count("products", "sku", "codex=_t%")) .isZero();
        assertThat(count("inquiries", "email", "codex=_t%")) .isZero();
    }

    @Test
    void uploadTestDirectoryContainsNoFiles() throws IOException {
        Path storageRoot = Path.of("target", "test-storage");
        if (!Files.exists(storageRoot)) {
            return;
        }
        try (var paths = Files.walk(storageRoot)) {
            assertThat(paths.filter(Files::isRegularFile)).isEmpty();
        }
    }

    private int count(String table, String column, String pattern) {
        // 表名与列名均是本测试内固定白名单常量；业务值继续使用参数绑定。
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " LIKE ? ESCAPE '='",
                Integer.class,
                pattern);
    }
}
