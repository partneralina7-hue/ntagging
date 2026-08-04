package com.ntagging.admin.product;

import java.util.List;
import java.util.Map;

/** 直接对应现有 products 表的后台写入字段，不包含价格、库存或订单信息。 */
public record AdminProductRequest(
        String categoryId,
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
        Boolean featured,
        Integer sortOrder,
        Boolean published,
        String seoTitle,
        String seoDescription) {
}
