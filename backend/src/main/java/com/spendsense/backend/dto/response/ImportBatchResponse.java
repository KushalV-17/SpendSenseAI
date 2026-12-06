package com.spendsense.backend.dto.response;
import java.time.Instant;
import java.util.UUID;
public record ImportBatchResponse(UUID importId,String fileName,String status,int totalRows,
        Instant createdAt,Instant confirmedAt,ImportResult result) {}
