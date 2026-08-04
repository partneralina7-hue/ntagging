package com.ntagging.inquiry;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.UUID;

/** 不接收数据库 ID 的不可预测公开编号生成器。 */
@Component
public class PublicNumberGenerator {

    public String generate() {
        String opaque = UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        return "INQ-" + opaque.substring(0, 20);
    }
}
