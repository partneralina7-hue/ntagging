package com.ntagging.admin.category;

import com.ntagging.catalog.category.Category;
import com.ntagging.catalog.category.CategoryRepository;
import com.ntagging.catalog.product.ProductRepository;
import com.ntagging.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** 后台分类的写入、树关系与发布约束入口。 */
@Service
public class AdminCategoryService {

    private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public AdminCategoryService(CategoryRepository categoryRepository, ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<AdminCategoryResponse> findAll() {
        return categoryRepository.findAllByOrderBySortOrderAscNameAscIdAsc().stream().map(this::response).toList();
    }

    @Transactional
    public AdminCategoryResponse create(AdminCategoryRequest request) {
        lockCategoryStructure();
        Normalized normalized = normalize(request);
        if (categoryRepository.existsBySlugAndIdNot(normalized.slug(), -1L)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category slug already exists.");
        }
        Category parent = resolveParent(normalized.parentId(), null, normalized.published());
        return response(categoryRepository.saveAndFlush(new Category(
                parent, normalized.name(), normalized.slug(), normalized.sortOrder(), normalized.published())));
    }

    @Transactional
    public AdminCategoryResponse update(Long id, AdminCategoryRequest request) {
        lockCategoryStructure();
        Category category = requireCategory(id);
        Normalized normalized = normalize(request);
        if (categoryRepository.existsBySlugAndIdNot(normalized.slug(), id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category slug already exists.");
        }
        Category parent = resolveParent(normalized.parentId(), category, normalized.published());
        if (category.isPublished() && !normalized.published()
                && categoryRepository.existsByParentIdAndPublishedTrue(id)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Published child categories must be unpublished first.");
        }
        category.update(parent, normalized.name(), normalized.slug(), normalized.sortOrder(), normalized.published());
        return response(categoryRepository.saveAndFlush(category));
    }

    @Transactional
    public void delete(Long id) {
        lockCategoryStructure();
        Category category = requireCategory(id);
        if (categoryRepository.existsByParentId(id) || productRepository.existsByCategoryId(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Category is still referenced.");
        }
        categoryRepository.delete(category);
        categoryRepository.flush();
    }

    private Category resolveParent(Long parentId, Category current, boolean published) {
        if (parentId == null) {
            return null;
        }
        if (current != null && current.getId().equals(parentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Category cannot be its own parent.");
        }
        Category parent = requireCategory(parentId);
        if (published && !parent.isPublished()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Published category requires a published parent.");
        }

        // 从候选父级逐级向上追溯；遇到当前节点即表示本次更新会形成环。
        Category cursor = parent;
        while (cursor != null) {
            if (current != null && current.getId().equals(cursor.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "Category hierarchy cannot contain a cycle.");
            }
            cursor = cursor.getParent();
        }
        return parent;
    }

    private void lockCategoryStructure() {
        // 必须在读取待修改分类及其父链之前加锁；否则等待方仍可能使用锁前读取的旧快照。
        categoryRepository.lockAllForStructureChange();
    }

    private Category requireCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Category not found."));
    }

    private Normalized normalize(AdminCategoryRequest request) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category.");
        }
        String name = trim(request.name());
        String slug = trim(request.slug());
        slug = slug == null ? null : slug.toLowerCase(Locale.ROOT);
        if (name == null || name.length() > 200 || slug == null || slug.length() > 200 || !SLUG.matcher(slug).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category.");
        }
        return new Normalized(parseId(request.parentId()), name, slug,
                request.sortOrder() == null ? 0 : request.sortOrder(), Boolean.TRUE.equals(request.published()));
    }

    private Long parseId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category parent.");
        }
    }

    private String trim(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private AdminCategoryResponse response(Category category) {
        return new AdminCategoryResponse(category.getId().toString(),
                category.getParent() == null ? null : category.getParent().getId().toString(),
                category.getName(), category.getSlug(), category.getSortOrder(), category.isPublished());
    }

    private record Normalized(Long parentId, String name, String slug, int sortOrder, boolean published) {
    }
}
