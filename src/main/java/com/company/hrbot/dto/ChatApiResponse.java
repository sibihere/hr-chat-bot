package com.company.hrbot.dto;

import java.time.Instant;

public record ChatApiResponse(
        String conversationId,
        String response,
        Instant timestamp
) {}
