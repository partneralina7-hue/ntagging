package com.ntagging.catalog.product;

import com.ntagging.catalog.category.Category;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 商品持久化模型。价格、库存和订单字段不属于首期询盘商城范围。
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, unique = true, length = 100)
    private String sku;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(nullable = false, unique = true, length = 200)
    private String slug;

    @Column(columnDefinition = "text")
    private String summary;

    @Column(columnDefinition = "longtext")
    private String description;

    @Column(name = "main_image_url", length = 2048)
    private String mainImageUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "gallery_images", nullable = false, columnDefinition = "json")
    private List<String> galleryImages;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private List<String> features;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private Map<String, String> specifications;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "json")
    private List<String> applications;

    @Column(name = "document_url", length = 2048)
    private String documentUrl;

    @Column(nullable = false)
    private boolean featured;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean published;

    @Column(name = "seo_title", length = 255)
    private String seoTitle;

    @Column(name = "seo_description", length = 1000)
    private String seoDescription;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected Product() {
        // 仅供 JPA 反射创建实体。
    }

    public Product(
            Category category, String sku, String name, String slug, String summary, String description,
            String mainImageUrl, List<String> galleryImages, List<String> features,
            Map<String, String> specifications, List<String> applications, String documentUrl,
            boolean featured, int sortOrder, boolean published, String seoTitle, String seoDescription) {
        update(category, sku, name, slug, summary, description, mainImageUrl, galleryImages, features,
                specifications, applications, documentUrl, featured, sortOrder, published, seoTitle, seoDescription);
    }

    /** 商品创建和更新共享同一赋值入口，JSON 集合已由上层归一为非空不可变快照。 */
    public void update(
            Category category, String sku, String name, String slug, String summary, String description,
            String mainImageUrl, List<String> galleryImages, List<String> features,
            Map<String, String> specifications, List<String> applications, String documentUrl,
            boolean featured, int sortOrder, boolean published, String seoTitle, String seoDescription) {
        this.category = category;
        this.sku = sku;
        this.name = name;
        this.slug = slug;
        this.summary = summary;
        this.description = description;
        this.mainImageUrl = mainImageUrl;
        this.galleryImages = galleryImages;
        this.features = features;
        this.specifications = specifications;
        this.applications = applications;
        this.documentUrl = documentUrl;
        this.featured = featured;
        this.sortOrder = sortOrder;
        this.published = published;
        this.seoTitle = seoTitle;
        this.seoDescription = seoDescription;
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getSummary() {
        return summary;
    }

    public String getDescription() {
        return description;
    }

    public String getMainImageUrl() {
        return mainImageUrl;
    }

    public List<String> getGalleryImages() {
        return galleryImages;
    }

    public List<String> getFeatures() {
        return features;
    }

    public Map<String, String> getSpecifications() {
        return specifications;
    }

    public List<String> getApplications() {
        return applications;
    }

    public String getDocumentUrl() {
        return documentUrl;
    }

    public boolean isFeatured() {
        return featured;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isPublished() {
        return published;
    }

    public String getSeoTitle() {
        return seoTitle;
    }

    public String getSeoDescription() {
        return seoDescription;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
