package com.ntagging.inquiry;

import com.ntagging.web.ClientAddressResolver;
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
    private final ClientAddressResolver clientAddressResolver;

    public PublicInquiryController(
            PublicInquiryService inquiryService, ClientAddressResolver clientAddressResolver) {
        this.inquiryService = inquiryService;
        this.clientAddressResolver = clientAddressResolver;
    }

    @PostMapping
    public ResponseEntity<PublicInquiryResponse> submit(
            @RequestBody(required = false) PublicInquiryRequest request, HttpServletRequest servletRequest) {
        PublicInquiryResponse response = inquiryService.submit(request, clientAddressResolver.resolve(servletRequest));
        return ResponseEntity.created(URI.create("/api/inquiries/" + response.publicNumber())).body(response);
    }
}
