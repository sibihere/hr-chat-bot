package com.company.hrbot.dto;

import java.time.Instant;

public record DocumentUploadResponse(
        Integer documentId,
        String fileName,
        Integer chunksCreated,
        Instant uploadedAt
) {}
