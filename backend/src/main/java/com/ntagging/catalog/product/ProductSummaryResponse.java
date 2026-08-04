package com.ntagging.catalog.product;

import java.util.List;

/**
 * 商品列表响应，仅包含目录卡片所需公开字段。
 */
public record ProductSummaryResponse(
        String id,
        String categoryId,
        String categoryName,
        String categorySlug,
        String sku,
        String name,
        String slug,
        String summary,
        String mainImageUrl,
        List<String> applications,
        boolean featured
) {
}
