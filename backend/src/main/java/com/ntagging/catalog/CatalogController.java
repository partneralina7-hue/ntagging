package com.ntagging.catalog;

import com.ntagging.catalog.category.CategoryResponse;
import com.ntagging.catalog.category.CategoryService;
import com.ntagging.catalog.product.ProductDetailResponse;
import com.ntagging.catalog.product.ProductPageResponse;
import com.ntagging.catalog.product.ProductService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 无需登录的公共目录入口。写操作和后台管理能力不属于本任务。
 */
@RestController
@RequestMapping("/api")
public class CatalogController {

    private final CategoryService categoryService;
    private final ProductService productService;

    public CatalogController(CategoryService categoryService, ProductService productService) {
        this.categoryService = categoryService;
        this.productService = productService;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return categoryService.findPublishedCategories();
    }

    @GetMapping("/products")
    public ProductPageResponse products(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String application,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(48) int size) {
        return productService.findPublishedProducts(category, keyword, application, page, size);
    }

    @GetMapping("/products/{slug}")
    public ProductDetailResponse product(@PathVariable String slug) {
        return productService.findPublishedProduct(slug);
    }
}
