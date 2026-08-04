package com.ntagging.inquiry;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;

import static org.assertj.core.api.Assertions.assertThat;

/** 锁定同步流式导出契约，防止恢复为全量 byte[] 响应。 */
class AdminInquiryStreamingContractTest {

    @Test
    void controllerAndServiceWriteDirectlyToResponseStreamInsteadOfReturningByteArray() throws Exception {
        assertThat(AdminInquiryController.class
                .getMethod("export", String.class, String.class, HttpServletResponse.class)
                .getReturnType()).isEqualTo(void.class);
        assertThat(AdminInquiryService.class
                .getMethod("export", String.class, String.class, OutputStream.class)
                .getReturnType()).isEqualTo(void.class);
    }
}
