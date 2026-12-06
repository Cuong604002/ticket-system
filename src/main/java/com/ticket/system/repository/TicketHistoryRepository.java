package com.ticket.system.repository;

import com.ticket.system.entity.TicketHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketHistoryRepository
        extends JpaRepository<TicketHistory, Long> {

    // Lấy lịch sử của một Ticket, mới nhất trước
    List<TicketHistory> findByTicket_IdOrderByChangedAtDesc(Long ticketId);

    // Lấy toàn bộ lịch sử, mới nhất trước
    List<TicketHistory> findAllByOrderByChangedAtDesc();
}