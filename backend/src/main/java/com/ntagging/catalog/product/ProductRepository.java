package com.ntagging.catalog.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

/**
 * 公共商品查询的数据访问入口。发布状态、筛选和业务排序均在数据库完成。
 */
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsByCategoryId(Long categoryId);

    boolean existsBySkuAndIdNot(String sku, Long id);

    boolean existsBySlugAndIdNot(String slug, Long id);

    @Query(value = """
            SELECT p.*
            FROM products p
            INNER JOIN product_categories c ON c.id = p.category_id
            WHERE p.published = TRUE
              AND c.published = TRUE
              AND (:category IS NULL OR c.slug = :category)
              AND (:keyword IS NULL
                   OR LOWER(p.name) LIKE CONCAT('%', LOWER(:keyword), '%') ESCAPE '!'
                   OR LOWER(p.sku) LIKE CONCAT('%', LOWER(:keyword), '%') ESCAPE '!'
                   OR LOWER(COALESCE(p.summary, '')) LIKE CONCAT('%', LOWER(:keyword), '%') ESCAPE '!')
              AND (:application IS NULL
                   OR JSON_CONTAINS(p.applications, JSON_QUOTE(:application), '$') = 1)
            ORDER BY p.featured DESC, p.sort_order ASC, p.created_at DESC, p.id DESC
            """,
            countQuery = """
                    SELECT COUNT(*)
                    FROM products p
                    INNER JOIN product_categories c ON c.id = p.category_id
                    WHERE p.published = TRUE
                      AND c.published = TRUE
                      AND (:category IS NULL OR c.slug = :category)
                      AND (:keyword IS NULL
                           OR LOWER(p.name) LIKE CONCAT('%', LOWER(:keyword), '%') ESCAPE '!'
                           OR LOWER(p.sku) LIKE CONCAT('%', LOWER(:keyword), '%') ESCAPE '!'
                           OR LOWER(COALESCE(p.summary, '')) LIKE CONCAT('%', LOWER(:keyword), '%') ESCAPE '!')
                      AND (:application IS NULL
                           OR JSON_CONTAINS(p.applications, JSON_QUOTE(:application), '$') = 1)
                    """,
            nativeQuery = true)
    Page<Product> findPublishedCatalog(
            @Param("category") String category,
            @Param("keyword") String keyword,
            @Param("application") String application,
            Pageable pageable);

    @Query("""
            SELECT p
            FROM Product p
            JOIN FETCH p.category c
            WHERE p.slug = :slug
              AND p.published = true
              AND c.published = true
            """)
    Optional<Product> findPublishedBySlug(@Param("slug") String slug);

    @Query("""
            SELECT p FROM Product p JOIN FETCH p.category c
            WHERE p.id = :id AND p.published = true AND c.published = true
            """)
    Optional<Product> findPublishedById(@Param("id") Long id);
}
