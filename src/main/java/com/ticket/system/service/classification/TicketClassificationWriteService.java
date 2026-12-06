package com.ticket.system.service.classification;

import com.ticket.system.classification.ai.client.AiServiceInvalidResponseException;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import com.ticket.system.dto.TicketResponse;
import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

@Service
public class TicketClassificationWriteService {

    private final TicketRepository ticketRepository;

    public TicketClassificationWriteService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    @Transactional
    public TicketResponse applyResult(
            TicketClassificationSnapshot snapshot,
            AiClassificationResponse aiResult) {

        Ticket ticket = ticketRepository.findByIdForUpdate(snapshot.ticketId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy Ticket có ID: " + snapshot.ticketId()
                ));

        if (!"NEW".equals(ticket.getStatus())) {
            throw conflict("Ticket không còn ở trạng thái NEW.");
        }
        if (!Objects.equals(ticket.getContent(), snapshot.content())) {
            throw conflict("Nội dung Ticket đã thay đổi trong lúc phân loại.");
        }

        String newStatus = statusFor(aiResult);
        ticket.setCategory(aiResult.category());
        ticket.setStatus(newStatus);

        Ticket savedTicket = ticketRepository.save(ticket);
        return convertToResponse(savedTicket);
    }

    private String statusFor(AiClassificationResponse result) {
        if (result == null || result.category() == null || result.abstained() == null) {
            throw new AiServiceInvalidResponseException(
                    "AI Service response is missing classification fields."
            );
        }

        return switch (result.category()) {
            case "PAYMENT", "ACCOUNT", "TECHNICAL" -> {
                if (!Boolean.FALSE.equals(result.abstained())) {
                    throw invalidCategoryCombination();
                }
                yield "CLASSIFIED";
            }
            case "UNCATEGORIZED" -> {
                if (!Boolean.TRUE.equals(result.abstained())) {
                    throw invalidCategoryCombination();
                }
                yield "PENDING_REVIEW";
            }
            default -> throw new AiServiceInvalidResponseException(
                    "AI Service response contains an unsupported category."
            );
        };
    }

    private AiServiceInvalidResponseException invalidCategoryCombination() {
        return new AiServiceInvalidResponseException(
                "AI Service response category and abstained flag are inconsistent."
        );
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private TicketResponse convertToResponse(Ticket ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketCode(),
                ticket.getCustomerName(),
                ticket.getContent(),
                ticket.getStatus(),
                ticket.getCategory(),
                ticket.getMatchScore(),
                ticket.getCreatedAt(),
                ticket.getAssignedDepartment(),
                ticket.getRoutedAt()
        );
    }
}
