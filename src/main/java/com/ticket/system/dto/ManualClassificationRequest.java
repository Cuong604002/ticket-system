package com.ticket.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class ManualClassificationRequest {

    @NotBlank(message = "Category không được để trống")
    @Pattern(
            regexp = "PAYMENT|ACCOUNT|TECHNICAL",
            message = "Category chỉ được là PAYMENT, ACCOUNT hoặc TECHNICAL"
    )
    private String category;

    @NotBlank(message = "Tên nhân viên xử lý không được để trống")
    private String reviewerName;

    @NotBlank(message = "Lý do phân loại không được để trống")
    private String note;

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getReviewerName() {
        return reviewerName;
    }

    public void setReviewerName(String reviewerName) {
        this.reviewerName = reviewerName;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}