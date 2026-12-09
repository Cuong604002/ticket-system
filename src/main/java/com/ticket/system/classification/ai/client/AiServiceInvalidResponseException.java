package com.ticket.system.classification.ai.client;

public class AiServiceInvalidResponseException extends AiServiceException {

    public AiServiceInvalidResponseException(String message) {
        super(message);
    }

    public AiServiceInvalidResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}
