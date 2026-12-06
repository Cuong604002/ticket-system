package com.ticket.system.classification.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiClassificationRequest(
        @JsonProperty("requestId")
        @NotBlank
        @Size(max = 128)
        String requestId,

        @JsonProperty("content")
        @NotBlank
        @Size(max = 10_000)
        String content
) {
}
