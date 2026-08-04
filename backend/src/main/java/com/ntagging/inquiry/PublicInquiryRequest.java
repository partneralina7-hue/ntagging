package com.ntagging.inquiry;

/** 公共询盘输入；蜜罐判断必须先于普通字段校验。 */
public record PublicInquiryRequest(
        String productId,
        String name,
        String company,
        String country,
        String email,
        String phone,
        String quantity,
        String message,
        String website) {
}
