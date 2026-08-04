package com.ntagging.inquiry;

/** 后台只允许修改状态与内部备注。 */
public record AdminInquiryUpdateRequest(String status, String internalNotes) {
}
