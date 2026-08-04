package com.ntagging.inquiry;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/** 匿名询盘 HTTP 入口；首期只信任容器 remoteAddr。 */
@RestController
@RequestMapping("/api/inquiries")
public class PublicInquiryController {

    private final PublicInquiryService inquiryService;

    public PublicInquiryController(PublicInquiryService inquiryService) {
        this.inquiryService = inquiryService;
    }

    @PostMapping
    public ResponseEntity<PublicInquiryResponse> submit(
            @RequestBody(required = false) PublicInquiryRequest request, HttpServletRequest servletRequest) {
        PublicInquiryResponse response = inquiryService.submit(request, servletRequest.getRemoteAddr());
        return ResponseEntity.created(URI.create("/api/inquiries/" + response.publicNumber())).body(response);
    }
}
