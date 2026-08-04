package com.ntagging.inquiry;

import java.util.List;

/** 后台询盘分页契约。 */
public record AdminInquiryPageResponse(
        List<AdminInquiryResponse> records,
        long total,
        int page,
        int size,
        int totalPages) {
}
