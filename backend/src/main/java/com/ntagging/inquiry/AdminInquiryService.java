package com.ntagging.inquiry;

import com.ntagging.catalog.product.Product;
import com.ntagging.web.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** 后台询盘筛选、状态变更和 CSV 导出唯一业务入口。 */
@Service
public class AdminInquiryService {

    private static final String[] CSV_HEADER = {
            "publicNumber", "productSku", "productName", "name", "company", "country", "email",
            "phone", "quantity", "message", "status", "internalNotes", "createdAt"
    };

    private final InquiryRepository inquiryRepository;
    private final EntityManager entityManager;
    private final int exportPageSize;

    public AdminInquiryService(
            InquiryRepository inquiryRepository,
            EntityManager entityManager,
            @Value("${ntagging.inquiry.export-page-size:500}") int exportPageSize) {
        this.inquiryRepository = inquiryRepository;
        this.entityManager = entityManager;
        if (exportPageSize < 1) {
            throw new IllegalArgumentException("Inquiry export page size must be positive.");
        }
        this.exportPageSize = exportPageSize;
    }

    @Transactional(readOnly = true)
    public AdminInquiryPageResponse findAll(String status, String keyword, int page, int size) {
        Page<Inquiry> inquiries = inquiryRepository.findAll(specification(status, keyword),
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        return new AdminInquiryPageResponse(inquiries.getContent().stream().map(this::response).toList(),
                inquiries.getTotalElements(), page, size, inquiries.getTotalPages());
    }

    @Transactional
    public AdminInquiryResponse update(Long id, AdminInquiryUpdateRequest request) {
        Inquiry inquiry = inquiryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Inquiry not found."));
        if (request == null) {
            throw badRequest();
        }
        InquiryStatus status = parseStatus(request.status(), true);
        String notes = trim(request.internalNotes());
        if (notes != null && notes.length() > 5000) {
            throw badRequest();
        }
        inquiry.updateHandling(status, notes);
        return response(inquiryRepository.saveAndFlush(inquiry));
    }

    @Transactional(readOnly = true)
    public void export(String status, String keyword, OutputStream outputStream) throws IOException {
        BufferedWriter csv = new BufferedWriter(new OutputStreamWriter(outputStream, StandardCharsets.UTF_8));
        appendRow(csv, CSV_HEADER);
        int pageNumber = 0;
        Page<Inquiry> page;
        do {
            page = inquiryRepository.findAll(specification(status, keyword), PageRequest.of(
                    pageNumber, exportPageSize,
                    Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
            for (Inquiry inquiry : page.getContent()) {
                Product product = inquiry.getProduct();
                appendRow(csv, new String[]{
                        inquiry.getPublicNumber(), product == null ? null : product.getSku(),
                        product == null ? null : product.getName(), inquiry.getName(), inquiry.getCompany(),
                        inquiry.getCountry(), inquiry.getEmail(), inquiry.getPhone(), inquiry.getQuantity(),
                        inquiry.getMessage(), inquiry.getStatus().name(), inquiry.getInternalNotes(),
                        inquiry.getCreatedAt() == null ? null : inquiry.getCreatedAt().toString()
                });
            }
            // JPA 一级缓存也会持有已读实体；逐页清理后，内存上限才真正与 page size 一致。
            entityManager.clear();
            pageNumber++;
        } while (page.hasNext());
        csv.flush();
    }

    private void appendRow(BufferedWriter csv, String[] fields) throws IOException {
        for (int index = 0; index < fields.length; index++) {
            if (index > 0) {
                csv.write(',');
            }
            csv.write(CsvEscaper.escape(fields[index]));
        }
        csv.write("\r\n");
    }

    private Specification<Inquiry> specification(String statusValue, String keywordValue) {
        InquiryStatus status = parseStatus(statusValue, false);
        String keyword = trim(keywordValue);
        return (root, query, builder) -> {
            if (!Long.class.equals(query.getResultType()) && !long.class.equals(query.getResultType())) {
                root.fetch("product", JoinType.LEFT);
                query.distinct(true);
            }
            var predicate = builder.conjunction();
            if (status != null) {
                predicate = builder.and(predicate, builder.equal(root.get("status"), status));
            }
            if (keyword != null) {
                String pattern = "%" + escapeLike(keyword.toLowerCase(Locale.ROOT)) + "%";
                predicate = builder.and(predicate, builder.or(
                        builder.like(builder.lower(root.get("name")), pattern, '!'),
                        builder.like(builder.lower(root.get("company")), pattern, '!'),
                        builder.like(builder.lower(root.get("email")), pattern, '!'),
                        builder.like(builder.lower(root.get("publicNumber")), pattern, '!')));
            }
            return predicate;
        };
    }

    private InquiryStatus parseStatus(String value, boolean required) {
        String normalized = trim(value);
        if (normalized == null) {
            if (required) {
                throw badRequest();
            }
            return null;
        }
        try {
            return InquiryStatus.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw badRequest();
        }
    }

    private AdminInquiryResponse response(Inquiry inquiry) {
        Product product = inquiry.getProduct();
        return new AdminInquiryResponse(inquiry.getId().toString(), inquiry.getPublicNumber(),
                product == null ? null : product.getId().toString(), product == null ? null : product.getSku(),
                product == null ? null : product.getName(), inquiry.getName(), inquiry.getCompany(),
                inquiry.getCountry(), inquiry.getEmail(), inquiry.getPhone(), inquiry.getQuantity(),
                inquiry.getMessage(), inquiry.getStatus(), inquiry.getInternalNotes(), inquiry.getCreatedAt(),
                inquiry.getUpdatedAt());
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private String trim(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private ApiException badRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Invalid inquiry update or filter.");
    }
}
