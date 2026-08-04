package com.ntagging;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 验证测试配置下的 Spring 应用入口能够创建完整应用上下文。
 */
@SpringBootTest
@ActiveProfiles("test")
class ApplicationContextTest {

    @Test
    void contextLoads() {
        // Spring Boot 在测试初始化阶段创建应用上下文；此方法执行即表示创建成功。
    }
}
