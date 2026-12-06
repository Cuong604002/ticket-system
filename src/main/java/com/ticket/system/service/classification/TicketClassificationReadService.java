package com.ticket.system.service.classification;

import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TicketClassificationReadService {

    private final TicketRepository ticketRepository;

    public TicketClassificationReadService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public TicketClassificationSnapshot loadSnapshot(Long ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy Ticket có ID: " + ticketId
                ));

        if (!"NEW".equals(ticket.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Chỉ Ticket ở trạng thái NEW mới được phân loại lần đầu."
            );
        }

        return new TicketClassificationSnapshot(ticket.getId(), ticket.getContent());
    }
}
