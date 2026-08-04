package com.ntagging.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 交付门禁：共享 SIT 仍只有四张业务表，且没有本任务随机测试数据。 */
@SpringBootTest
@ActiveProfiles("test")
class Task4DatabaseVerificationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void schemaAndTaskFourResidueRemainClean() {
        List<String> tables = jdbcTemplate.queryForList("""
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                        ORDER BY table_name
                        """, String.class);
        // MySQL collation may ignore punctuation when ordering，门禁只关注集合，不依赖排序细节。
        assertThat(tables).containsExactlyInAnyOrder(
                "admin_users", "flyway_schema_history", "inquiries", "product_categories", "products");

        assertThat(count("admin_users", "username", "codex=_t4=_%")).isZero();
        assertThat(count("products", "sku", "codex=_t4=_%")).isZero();
        assertThat(count("inquiries", "name", "codex=_t4=_%")).isZero();
        assertThat(count("product_categories", "slug", "codex-t4-%")).isZero();
    }

    private int count(String table, String column, String pattern) {
        // 表名与列名仅由本测试内固定常量提供；测试数据模式使用参数绑定和显式转义。
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " LIKE ? ESCAPE '='",
                Integer.class, pattern);
    }
}
