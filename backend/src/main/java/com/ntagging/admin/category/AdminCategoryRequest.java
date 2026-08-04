package com.ntagging.admin.category;

/** 分类写入字段；业务归一化和引用校验由 Service 统一完成。 */
public record AdminCategoryRequest(
        String parentId,
        String name,
        String slug,
        Integer sortOrder,
        Boolean published) {
}
