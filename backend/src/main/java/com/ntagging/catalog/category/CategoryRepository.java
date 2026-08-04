package com.ntagging.catalog.category;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * 分类的数据访问入口；排序在数据库完成，避免不同调用方产生不同目录顺序。
 */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findAllByPublishedTrueOrderBySortOrderAscNameAsc();

    List<Category> findAllByOrderBySortOrderAscNameAscIdAsc();

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByParentId(Long parentId);

    boolean existsByParentIdAndPublishedTrue(Long parentId);

    /**
     * 分类层级是整棵树上的共享结构。结构写入前按主键固定顺序锁定现有分类行，
     * 让并发的改父级、创建和删除依次执行，避免两个事务基于同一份旧父链同时形成环。
     * 原生 FOR UPDATE 语法同时兼容当前 SIT 的 MySQL 5.7 与生产门禁的 MySQL 8。
     */
    @Query(value = "SELECT id FROM product_categories ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Long> lockAllForStructureChange();
}
