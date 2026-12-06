package com.ticket.system.classification.ai.client;

public class AiServiceTimeoutException extends AiServiceException {

    public AiServiceTimeoutException(String message) {
        super(message);
    }

    public AiServiceTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
