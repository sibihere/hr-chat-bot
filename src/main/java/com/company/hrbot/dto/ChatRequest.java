package com.company.hrbot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ChatRequest(
        String conversationId,
        @NotNull Integer employeeId,
        @NotBlank String message
) {}
