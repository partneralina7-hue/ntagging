package com.ntagging.admin.product;

import com.ntagging.catalog.category.Category;
import com.ntagging.catalog.category.CategoryRepository;
import com.ntagging.catalog.product.Product;
import com.ntagging.catalog.product.ProductRepository;
import com.ntagging.web.ApiException;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 后台商品管理服务，集中校验引用、JSON 容量、URL 与唯一性。 */
@Service
public class AdminProductService {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public AdminProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public AdminProductPageResponse findAll(
            String keyword, String categoryId, Boolean published, int page, int size) {
        Long parsedCategoryId = parseId(categoryId, false);
        String normalizedKeyword = trim(keyword);
        Specification<Product> specification = (root, query, builder) -> {
            // Spring Data 在需要总页数时会复用 Specification 生成 COUNT 查询；COUNT 不能带 fetch join。
            if (!Long.class.equals(query.getResultType()) && !long.class.equals(query.getResultType())) {
                root.fetch("category", JoinType.INNER);
                query.distinct(true);
            }
            var predicate = builder.conjunction();
            if (parsedCategoryId != null) {
                predicate = builder.and(predicate, builder.equal(root.get("category").get("id"), parsedCategoryId));
            }
            if (published != null) {
                predicate = builder.and(predicate, builder.equal(root.get("published"), published));
            }
            if (normalizedKeyword != null) {
                String pattern = "%" + escapeLike(normalizedKeyword.toLowerCase(Locale.ROOT)) + "%";
                predicate = builder.and(predicate, builder.or(
                        builder.like(builder.lower(root.get("name")), pattern, '!'),
                        builder.like(builder.lower(root.get("sku")), pattern, '!'),
                        builder.like(builder.lower(root.get("slug")), pattern, '!')));
            }
            return predicate;
        };
        Page<Product> products = productRepository.findAll(specification,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"))));
        return new AdminProductPageResponse(
                products.getContent().stream().map(this::response).toList(),
                products.getTotalElements(), page, size, products.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminProductResponse findOne(Long id) {
        return response(requireProduct(id));
    }

    @Transactional
    public AdminProductResponse create(AdminProductRequest request) {
        Normalized normalized = normalize(request);
        assertUnique(normalized.sku(), normalized.slug(), -1L);
        Product product = new Product(normalized.category(), normalized.sku(), normalized.name(), normalized.slug(),
                normalized.summary(), normalized.description(), normalized.mainImageUrl(), normalized.galleryImages(),
                normalized.features(), normalized.specifications(), normalized.applications(), normalized.documentUrl(),
                normalized.featured(), normalized.sortOrder(), normalized.published(), normalized.seoTitle(),
                normalized.seoDescription());
        return response(productRepository.saveAndFlush(product));
    }

    @Transactional
    public AdminProductResponse update(Long id, AdminProductRequest request) {
        Product product = requireProduct(id);
        Normalized normalized = normalize(request);
        assertUnique(normalized.sku(), normalized.slug(), id);
        product.update(normalized.category(), normalized.sku(), normalized.name(), normalized.slug(),
                normalized.summary(), normalized.description(), normalized.mainImageUrl(), normalized.galleryImages(),
                normalized.features(), normalized.specifications(), normalized.applications(), normalized.documentUrl(),
                normalized.featured(), normalized.sortOrder(), normalized.published(), normalized.seoTitle(),
                normalized.seoDescription());
        return response(productRepository.saveAndFlush(product));
    }

    @Transactional
    public void delete(Long id) {
        Product product = requireProduct(id);
        productRepository.delete(product);
        // flush 使数据库 ON DELETE SET NULL 在 204 返回前已完成。
        productRepository.flush();
    }

    private Normalized normalize(AdminProductRequest request) {
        if (request == null) {
            throw badRequest();
        }
        Long categoryId = parseId(request.categoryId(), true);
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid product category."));
        String sku = required(request.sku(), 100);
        String name = required(request.name(), 255);
        String slug = required(request.slug(), 200).toLowerCase(Locale.ROOT);
        if (!SLUG.matcher(slug).matches()) {
            throw badRequest();
        }
        boolean published = Boolean.TRUE.equals(request.published());
        if (published && !category.isPublished()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Published product requires a published category.");
        }
        List<String> gallery = normalizeList(request.galleryImages(), 12, true);
        List<String> features = normalizeList(request.features(), 30, false);
        List<String> applications = normalizeList(request.applications(), 30, false);
        Map<String, String> specifications = normalizeMap(request.specifications(), 60);
        return new Normalized(category, sku, name, slug, trim(request.summary()), trim(request.description()),
                normalizeUrl(request.mainImageUrl()), gallery, features, specifications, applications,
                normalizeUrl(request.documentUrl()), Boolean.TRUE.equals(request.featured()),
                request.sortOrder() == null ? 0 : request.sortOrder(), published,
                optional(request.seoTitle(), 255), optional(request.seoDescription(), 1000));
    }

    private List<String> normalizeList(List<String> source, int maximum, boolean urls) {
        if (source == null) {
            return List.of();
        }
        if (source.size() > maximum) {
            throw badRequest();
        }
        List<String> normalized = new ArrayList<>(source.size());
        for (String value : source) {
            String trimmed = trim(value);
            if (trimmed == null) {
                throw badRequest();
            }
            normalized.add(urls ? normalizeUrl(trimmed) : trimmed);
        }
        return List.copyOf(normalized);
    }

    private Map<String, String> normalizeMap(Map<String, String> source, int maximum) {
        if (source == null) {
            return Map.of();
        }
        if (source.size() > maximum) {
            throw badRequest();
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            String normalizedKey = trim(key);
            String normalizedValue = trim(value);
            if (normalizedKey == null || normalizedValue == null) {
                throw badRequest();
            }
            normalized.put(normalizedKey, normalizedValue);
        });
        return Map.copyOf(normalized);
    }

    private String normalizeUrl(String value) {
        String normalized = trim(value);
        if (normalized == null) {
            return null;
        }
        if (normalized.length() > 2048) {
            throw badRequest();
        }
        if (normalized.contains("\\") || normalized.contains("..")) {
            throw badRequest();
        }
        if (normalized.startsWith("/uploads/")) {
            // 受控上传 URL 只会包含固定目录、UUID 与扩展名；拒绝百分号可阻断多层编码的遍历片段。
            if (normalized.contains("%")) {
                throw badRequest();
            }
            return normalized;
        }
        try {
            URI uri = URI.create(normalized);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                throw badRequest();
            }
            return normalized;
        } catch (IllegalArgumentException exception) {
            throw badRequest();
        }
    }

    private void assertUnique(String sku, String slug, Long id) {
        if (productRepository.existsBySkuAndIdNot(sku, id) || productRepository.existsBySlugAndIdNot(slug, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Product SKU or slug already exists.");
        }
    }

    private Product requireProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Product not found."));
    }

    private Long parseId(String value, boolean required) {
        if (value == null || value.isBlank()) {
            if (!required) {
                return null;
            }
            throw badRequest();
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw badRequest();
        }
    }

    private String required(String value, int maximum) {
        String normalized = trim(value);
        if (normalized == null || normalized.length() > maximum) {
            throw badRequest();
        }
        return normalized;
    }

    private String optional(String value, int maximum) {
        String normalized = trim(value);
        if (normalized != null && normalized.length() > maximum) {
            throw badRequest();
        }
        return normalized;
    }

    private String trim(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private ApiException badRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Invalid product.");
    }

    private AdminProductResponse response(Product product) {
        return new AdminProductResponse(product.getId().toString(), product.getCategory().getId().toString(),
                product.getCategory().getName(), product.getSku(), product.getName(), product.getSlug(),
                product.getSummary(), product.getDescription(), product.getMainImageUrl(),
                immutable(product.getGalleryImages()), immutable(product.getFeatures()),
                product.getSpecifications() == null ? Map.of() : Map.copyOf(product.getSpecifications()),
                immutable(product.getApplications()), product.getDocumentUrl(), product.isFeatured(),
                product.getSortOrder(), product.isPublished(), product.getSeoTitle(), product.getSeoDescription(),
                product.getCreatedAt(), product.getUpdatedAt());
    }

    private List<String> immutable(List<String> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private record Normalized(
            Category category, String sku, String name, String slug, String summary, String description,
            String mainImageUrl, List<String> galleryImages, List<String> features,
            Map<String, String> specifications, List<String> applications, String documentUrl,
            boolean featured, int sortOrder, boolean published, String seoTitle, String seoDescription) {
    }
}
