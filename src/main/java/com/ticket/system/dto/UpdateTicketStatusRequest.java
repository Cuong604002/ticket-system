package com.ticket.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class UpdateTicketStatusRequest {

    @NotBlank(message = "Status không được để trống")
    @Pattern(
            regexp = "IN_PROGRESS|COMPLETED",
            message = "Status chỉ được là IN_PROGRESS hoặc COMPLETED"
    )
    private String status;

    @NotBlank(message = "Người thực hiện không được để trống")
    private String changedBy;

    @NotBlank(message = "Ghi chú không được để trống")
    private String note;

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getChangedBy() {
        return changedBy;
    }

    public void setChangedBy(String changedBy) {
        this.changedBy = changedBy;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
