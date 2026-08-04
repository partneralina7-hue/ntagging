package com.ntagging.admin.product;

import java.util.List;

/** 后台商品分页契约。 */
public record AdminProductPageResponse(
        List<AdminProductResponse> records,
        long total,
        int page,
        int size,
        int totalPages) {
}
