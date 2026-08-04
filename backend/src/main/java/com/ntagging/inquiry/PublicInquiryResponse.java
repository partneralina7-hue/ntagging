package com.ntagging.inquiry;

/** 公共提交只返回不可预测编号和固定英文成功文案。 */
public record PublicInquiryResponse(String publicNumber, String message) {
}
