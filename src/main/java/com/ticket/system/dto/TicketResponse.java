
package com.ticket.system.dto;

import java.time.LocalDateTime;

public class TicketResponse {

    private Long id;
    private String ticketCode;
    private String customerName;
    private String content;
    private String status;
    private String category;
    private Double matchScore;
    private LocalDateTime createdAt;

    // Giai đoạn 8
    private String assignedDepartment;
    private LocalDateTime routedAt;

    public TicketResponse(
            Long id,
            String ticketCode,
            String customerName,
            String content,
            String status,
            String category,
            Double matchScore,
            LocalDateTime createdAt,
            String assignedDepartment,
            LocalDateTime routedAt) {

        this.id = id;
        this.ticketCode = ticketCode;
        this.customerName = customerName;
        this.content = content;
        this.status = status;
        this.category = category;
        this.matchScore = matchScore;
        this.createdAt = createdAt;
        this.assignedDepartment = assignedDepartment;
        this.routedAt = routedAt;
    }

    public Long getId() {
        return id;
    }

    public String getTicketCode() {
        return ticketCode;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getContent() {
        return content;
    }

    public String getStatus() {
        return status;
    }

    public String getCategory() {
        return category;
    }

    public Double getMatchScore() {
        return matchScore;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getAssignedDepartment() {
        return assignedDepartment;
    }

    public LocalDateTime getRoutedAt() {
        return routedAt;
    }
}
