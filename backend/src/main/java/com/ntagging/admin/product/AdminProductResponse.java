package com.ntagging.admin.product;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 后台商品完整 DTO；ID 均为字符串，实体和延迟代理不会泄漏。 */
public record AdminProductResponse(
        String id,
        String categoryId,
        String categoryName,
        String sku,
        String name,
        String slug,
        String summary,
        String description,
        String mainImageUrl,
        List<String> galleryImages,
        List<String> features,
        Map<String, String> specifications,
        List<String> applications,
        String documentUrl,
        boolean featured,
        int sortOrder,
        boolean published,
        String seoTitle,
        String seoDescription,
        Instant createdAt,
        Instant updatedAt) {
}
