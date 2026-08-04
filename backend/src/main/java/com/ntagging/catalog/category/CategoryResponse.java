package com.ntagging.catalog.category;

/**
 * 公共分类响应。ID 使用字符串，避免 JavaScript 对大整数产生精度损失。
 */
public record CategoryResponse(
        String id,
        String parentId,
        String name,
        String slug,
        int sortOrder
) {
}
