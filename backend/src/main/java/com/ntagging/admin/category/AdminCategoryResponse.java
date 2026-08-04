package com.ntagging.admin.category;

/** 后台分类 DTO，所有数据库 ID 均转换为字符串。 */
public record AdminCategoryResponse(
        String id,
        String parentId,
        String name,
        String slug,
        int sortOrder,
        boolean published) {
}
