package com.ntagging.admin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 交付门禁：共享 SIT 仍只有四张业务表；各 fixture 自行精确验证自己的随机批次零残留。 */
@SpringBootTest
@ActiveProfiles("test")
class Task4DatabaseVerificationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void schemaStillContainsOnlyTheFourApprovedBusinessTables() {
        List<String> tables = jdbcTemplate.queryForList("""
                        SELECT table_name
                        FROM information_schema.tables
                        WHERE table_schema = DATABASE()
                        ORDER BY table_name
                        """, String.class);
        // MySQL collation may ignore punctuation when ordering，门禁只关注集合，不依赖排序细节。
        assertThat(tables).containsExactlyInAnyOrder(
                "admin_users", "flyway_schema_history", "inquiries", "product_categories", "products");

    }
}
