package com.ntagging.catalog.category;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 公共分类查询服务，统一执行发布状态过滤和 DTO 映射。
 */
@Service
@Transactional(readOnly = true)
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public List<CategoryResponse> findPublishedCategories() {
        return categoryRepository.findAllByPublishedTrueOrderBySortOrderAscNameAsc().stream()
                .map(category -> new CategoryResponse(
                        category.getId().toString(),
                        category.getParent() == null ? null : category.getParent().getId().toString(),
                        category.getName(),
                        category.getSlug(),
                        category.getSortOrder()))
                .toList();
    }
}
