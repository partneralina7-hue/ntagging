package com.ntagging.inquiry;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** 公开编号生成器没有自增 ID 输入，编号不可从数据库顺序推导。 */
class PublicNumberGeneratorTest {

    @Test
    void generatedNumbersAreOpaqueUniqueAndUsePublicPrefix() {
        PublicNumberGenerator generator = new PublicNumberGenerator();
        Set<String> numbers = new HashSet<>();
        for (int index = 0; index < 100; index++) {
            numbers.add(generator.generate());
        }
        assertThat(numbers).hasSize(100)
                .allMatch(value -> value.matches("INQ-[A-Z0-9]{20}"))
                .noneMatch(value -> value.matches("INQ-\\d{1,10}"));
    }
}
