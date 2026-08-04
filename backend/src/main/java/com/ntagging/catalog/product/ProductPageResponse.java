package com.ntagging.catalog.product;

import java.util.List;

/**
 * 公共商品分页结构；字段名是对外固定契约。
 */
public record ProductPageResponse(
        List<ProductSummaryResponse> records,
        long total,
        int page,
        int size,
        int totalPages
) {
}
