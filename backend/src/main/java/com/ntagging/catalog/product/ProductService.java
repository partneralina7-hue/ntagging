package com.ntagging.catalog.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

/**
 * 公共商品目录服务，集中处理可见性、筛选参数归一化和 DTO 映射。
 */
@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public ProductPageResponse findPublishedProducts(
            String category, String keyword, String application, int page, int size) {
        Page<Product> products = productRepository.findPublishedCatalog(
                normalize(category), normalizeKeyword(keyword), normalize(application), PageRequest.of(page, size));

        List<ProductSummaryResponse> records = products.getContent().stream()
                .map(this::toSummary)
                .toList();
        return new ProductPageResponse(records, products.getTotalElements(), page, size, products.getTotalPages());
    }

    public ProductDetailResponse findPublishedProduct(String slug) {
        Product product = productRepository.findPublishedBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return toDetail(product);
    }

    private ProductSummaryResponse toSummary(Product product) {
        return new ProductSummaryResponse(
                product.getId().toString(),
                product.getCategory().getId().toString(),
                product.getCategory().getName(),
                product.getCategory().getSlug(),
                product.getSku(),
                product.getName(),
                product.getSlug(),
                product.getSummary(),
                product.getMainImageUrl(),
                immutableList(product.getApplications()),
                product.isFeatured());
    }

    private ProductDetailResponse toDetail(Product product) {
        return new ProductDetailResponse(
                product.getId().toString(),
                product.getCategory().getId().toString(),
                product.getCategory().getName(),
                product.getCategory().getSlug(),
                product.getSku(),
                product.getName(),
                product.getSlug(),
                product.getSummary(),
                product.getDescription(),
                product.getMainImageUrl(),
                immutableList(product.getGalleryImages()),
                immutableList(product.getFeatures()),
                product.getSpecifications() == null ? Map.of() : Map.copyOf(product.getSpecifications()),
                immutableList(product.getApplications()),
                product.getDocumentUrl(),
                product.isFeatured(),
                product.getSeoTitle(),
                product.getSeoDescription());
    }

    private List<String> immutableList(List<String> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeKeyword(String value) {
        String normalized = normalize(value);
        if (normalized == null) {
            return null;
        }
        // Repository 统一使用 ! 作为 LIKE 转义符；先转义自身，再转义两个 SQL 通配符。
        return normalized.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }
}
