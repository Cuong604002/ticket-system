package com.ticket.system.service.classification;

import com.ticket.system.classification.ai.client.AiClassificationClient;
import com.ticket.system.classification.ai.dto.AiClassificationRequest;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import com.ticket.system.dto.TicketResponse;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class TicketClassificationCoordinator {

    private final TicketClassificationReadService readService;
    private final TicketClassificationWriteService writeService;
    private final AiClassificationClient aiClassificationClient;

    public TicketClassificationCoordinator(
            TicketClassificationReadService readService,
            TicketClassificationWriteService writeService,
            AiClassificationClient aiClassificationClient) {
        this.readService = readService;
        this.writeService = writeService;
        this.aiClassificationClient = aiClassificationClient;
    }

    public TicketResponse classify(Long ticketId) {
        TicketClassificationSnapshot snapshot = readService.loadSnapshot(ticketId);
        AiClassificationRequest request = new AiClassificationRequest(
                UUID.randomUUID().toString(), snapshot.content()
        );

        AiClassificationResponse result = aiClassificationClient.classify(request);
        return writeService.applyResult(snapshot, result);
    }
}
