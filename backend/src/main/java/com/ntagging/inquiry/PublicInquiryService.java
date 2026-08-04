package com.ntagging.inquiry;

import com.ntagging.catalog.product.Product;
import com.ntagging.catalog.product.ProductRepository;
import com.ntagging.web.ApiException;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/** 匿名询盘的蜜罐、校验、商品可见性、限流与持久化入口。 */
@Service
public class PublicInquiryService {

    private static final String SUCCESS_MESSAGE = "Thank you. We will contact you shortly.";
    private final InquiryRepository inquiryRepository;
    private final ProductRepository productRepository;
    private final PublicNumberGenerator numberGenerator;
    private final InquiryRateLimiter rateLimiter;
    private final Validator validator;

    public PublicInquiryService(
            InquiryRepository inquiryRepository,
            ProductRepository productRepository,
            PublicNumberGenerator numberGenerator,
            InquiryRateLimiter rateLimiter,
            Validator validator) {
        this.inquiryRepository = inquiryRepository;
        this.productRepository = productRepository;
        this.numberGenerator = numberGenerator;
        this.rateLimiter = rateLimiter;
        this.validator = validator;
    }

    public PublicInquiryResponse submit(PublicInquiryRequest request, String remoteAddress) {
        // 蜜罐不触发字段或商品校验、不持久化也不计入限流，避免泄露判定结果。
        if (request != null && trim(request.website()) != null) {
            return response(numberGenerator.generate());
        }
        Normalized normalized = normalize(request);
        try {
            return rateLimiter.execute(remoteAddress, () -> persist(normalized));
        } catch (InquiryRateLimiter.RateLimitedException exception) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many inquiries. Please try again later.");
        }
    }

    @Transactional
    protected PublicInquiryResponse persist(Normalized normalized) {
        String publicNumber = numberGenerator.generate();
        inquiryRepository.saveAndFlush(new Inquiry(publicNumber, normalized.product(), normalized.name(),
                normalized.company(), normalized.country(), normalized.email(), normalized.phone(),
                normalized.quantity(), normalized.message()));
        return response(publicNumber);
    }

    private Normalized normalize(PublicInquiryRequest request) {
        if (request == null) {
            throw badRequest();
        }
        String name = required(request.name(), 200);
        String company = required(request.company(), 255);
        String country = required(request.country(), 100);
        String email = required(request.email(), 320);
        String phone = optional(request.phone(), 100);
        String quantity = optional(request.quantity(), 100);
        String message = required(request.message(), 5000);
        // 使用 Jakarta Bean Validation 的标准 Email 约束，避免维护不完整的自定义正则。
        if (!validator.validate(new EmailCandidate(email)).isEmpty()) {
            throw badRequest();
        }
        Product product = null;
        String productId = trim(request.productId());
        if (productId != null) {
            try {
                product = productRepository.findPublishedById(Long.valueOf(productId))
                        .orElseThrow(this::badRequest);
            } catch (NumberFormatException exception) {
                throw badRequest();
            }
        }
        return new Normalized(product, name, company, country, email, phone, quantity, message);
    }

    private PublicInquiryResponse response(String number) {
        return new PublicInquiryResponse(number, SUCCESS_MESSAGE);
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

    private ApiException badRequest() {
        return new ApiException(HttpStatus.BAD_REQUEST, "Invalid inquiry.");
    }

    private record Normalized(
            Product product, String name, String company, String country, String email,
            String phone, String quantity, String message) {
    }

    private record EmailCandidate(@Email String value) {
    }
}
