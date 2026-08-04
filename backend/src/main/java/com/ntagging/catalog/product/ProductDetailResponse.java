package com.ntagging.catalog.product;

import java.util.List;
import java.util.Map;

/**
 * 商品详情响应，不暴露实体、内部备注以及未确认的价格或库存信息。
 */
public record ProductDetailResponse(
        String id,
        String categoryId,
        String categoryName,
        String categorySlug,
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
        String seoTitle,
        String seoDescription
) {
}
