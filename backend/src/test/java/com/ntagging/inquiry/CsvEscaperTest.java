package com.ntagging.inquiry;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 验证 CSV 引号和公式注入防护。 */
class CsvEscaperTest {

    @Test
    void quotesEveryFieldAndPrefixesFormulaAfterLeadingWhitespace() {
        assertThat(CsvEscaper.escape("Hello, \"RFID\""))
                .isEqualTo("\"Hello, \"\"RFID\"\"\"");
        assertThat(CsvEscaper.escape("   =2+2"))
                .isEqualTo("\"'   =2+2\"");
        assertThat(CsvEscaper.escape("\t@cmd"))
                .isEqualTo("\"'\t@cmd\"");
        assertThat(CsvEscaper.escape("  \tplain"))
                .isEqualTo("\"'  \tplain\"");
        assertThat(CsvEscaper.escape(" +cmd")).isEqualTo("\"' +cmd\"");
        assertThat(CsvEscaper.escape("-cmd")).isEqualTo("\"'-cmd\"");
        assertThat(CsvEscaper.escape("\rline")).isEqualTo("\"'\rline\"");
        assertThat(CsvEscaper.escape("\nline")).isEqualTo("\"'\nline\"");
        assertThat(CsvEscaper.escape(null)).isEqualTo("\"\"");
    }
}
