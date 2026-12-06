package com.ticket.system.repository;

import com.ticket.system.entity.TicketStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketStatusHistoryRepository
        extends JpaRepository<TicketStatusHistory, Long> {

    List<TicketStatusHistory> findByTicket_IdOrderByChangedAtDesc(Long ticketId);

    List<TicketStatusHistory> findAllByOrderByChangedAtDesc();
}
