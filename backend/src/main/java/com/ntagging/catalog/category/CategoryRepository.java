package com.ntagging.catalog.category;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 分类的数据访问入口；排序在数据库完成，避免不同调用方产生不同目录顺序。
 */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findAllByPublishedTrueOrderBySortOrderAscNameAsc();

    List<Category> findAllByOrderBySortOrderAscNameAscIdAsc();

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByParentId(Long parentId);
}
