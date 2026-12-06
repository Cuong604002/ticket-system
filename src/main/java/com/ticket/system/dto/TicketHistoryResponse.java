package com.ticket.system.dto;

import java.time.LocalDateTime;

public record TicketHistoryResponse(
        Long id,
        Long ticketId,
        String changeType,
        String oldCategory,
        String newCategory,
        String oldStatus,
        String newStatus,
        String changedBy,
        LocalDateTime changedAt,
        String note
) {
}
