package com.ticket.system.classification.ai.client;

public class AiServiceUnavailableException extends AiServiceException {

    public AiServiceUnavailableException(String message) {
        super(message);
    }

    public AiServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
