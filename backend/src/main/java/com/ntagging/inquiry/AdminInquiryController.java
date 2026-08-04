package com.ntagging.inquiry;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** 后台询盘列表、状态更新与 CSV 导出 HTTP 映射。 */
@RestController
@RequestMapping("/api/admin/inquiries")
public class AdminInquiryController {

    private final AdminInquiryService inquiryService;

    public AdminInquiryController(AdminInquiryService inquiryService) {
        this.inquiryService = inquiryService;
    }

    @GetMapping
    public AdminInquiryPageResponse findAll(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return inquiryService.findAll(status, keyword, page, size);
    }

    @PutMapping("/{id}")
    public AdminInquiryResponse update(
            @PathVariable Long id, @RequestBody(required = false) AdminInquiryUpdateRequest request) {
        return inquiryService.update(id, request);
    }

    @GetMapping(value = "/export.csv", produces = "text/csv;charset=UTF-8")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("inquiries.csv").build().toString())
                .body(inquiryService.export(status, keyword));
    }
}
