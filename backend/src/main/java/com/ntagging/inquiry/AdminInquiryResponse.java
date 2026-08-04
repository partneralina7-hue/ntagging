package com.ntagging.inquiry;

import java.time.Instant;

/** 后台询盘 DTO，商品删除后 SKU/名称为空但询盘事实仍保留。 */
public record AdminInquiryResponse(
        String id,
        String publicNumber,
        String productId,
        String productSku,
        String productName,
        String name,
        String company,
        String country,
        String email,
        String phone,
        String quantity,
        String message,
        InquiryStatus status,
        String internalNotes,
        Instant createdAt,
        Instant updatedAt) {
}
