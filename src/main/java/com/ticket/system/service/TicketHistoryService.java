package com.ticket.system.service;

import com.ticket.system.dto.TicketHistoryResponse;
import com.ticket.system.entity.TicketHistory;
import com.ticket.system.entity.TicketStatusHistory;
import com.ticket.system.repository.TicketHistoryRepository;
import com.ticket.system.repository.TicketRepository;
import com.ticket.system.repository.TicketStatusHistoryRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Comparator;
import java.util.stream.Stream;

@Service
public class TicketHistoryService {

    private final TicketHistoryRepository ticketHistoryRepository;
    private final TicketRepository ticketRepository;
    private final TicketStatusHistoryRepository ticketStatusHistoryRepository;

    public TicketHistoryService(
            TicketHistoryRepository ticketHistoryRepository,
            TicketRepository ticketRepository,
            TicketStatusHistoryRepository ticketStatusHistoryRepository) {

        this.ticketHistoryRepository = ticketHistoryRepository;
        this.ticketRepository = ticketRepository;
        this.ticketStatusHistoryRepository = ticketStatusHistoryRepository;
    }

    // Lấy lịch sử của một Ticket
    @Transactional(readOnly = true)
    public List<TicketHistoryResponse> getHistoryByTicketId(Long ticketId) {

        // Kiểm tra Ticket có tồn tại không
        if (!ticketRepository.existsById(ticketId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Không tìm thấy Ticket có ID: " + ticketId
            );
        }

        // Lấy lịch sử phân loại và trạng thái theo Ticket ID
        List<TicketHistory> histories =
                ticketHistoryRepository
                        .findByTicket_IdOrderByChangedAtDesc(ticketId);
        List<TicketStatusHistory> statusHistories =
                ticketStatusHistoryRepository
                        .findByTicket_IdOrderByChangedAtDesc(ticketId);

        return mergeHistory(histories, statusHistories);
    }

    // Lấy toàn bộ lịch sử
    @Transactional(readOnly = true)
    public List<TicketHistoryResponse> getAllHistory() {

        List<TicketHistory> histories =
                ticketHistoryRepository
                        .findAllByOrderByChangedAtDesc();
        List<TicketStatusHistory> statusHistories =
                ticketStatusHistoryRepository
                        .findAllByOrderByChangedAtDesc();

        return mergeHistory(histories, statusHistories);
    }

    private List<TicketHistoryResponse> mergeHistory(
            List<TicketHistory> categoryHistories,
            List<TicketStatusHistory> statusHistories) {

        return Stream.concat(
                        categoryHistories.stream().map(this::convertCategoryHistory),
                        statusHistories.stream().map(this::convertStatusHistory)
                )
                .sorted(Comparator.comparing(
                        TicketHistoryResponse::changedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ))
                .toList();
    }

    // Chuyển lịch sử phân loại hiện có thành Response DTO
    private TicketHistoryResponse convertCategoryHistory(
            TicketHistory history) {

        return new TicketHistoryResponse(
                history.getId(),
                history.getTicket().getId(),
                "CATEGORY",
                history.getOldCategory(),
                history.getNewCategory(),
                null,
                null,
                history.getChangedBy(),
                history.getChangedAt(),
                history.getNote()
        );
    }

    private TicketHistoryResponse convertStatusHistory(
            TicketStatusHistory history) {

        return new TicketHistoryResponse(
                history.getId(),
                history.getTicket().getId(),
                "STATUS",
                null,
                null,
                history.getOldStatus(),
                history.getNewStatus(),
                history.getChangedBy(),
                history.getChangedAt(),
                history.getNote()
        );
    }
}
