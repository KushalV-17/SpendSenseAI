package com.spendsense.backend.dto.response;

import com.spendsense.backend.dto.request.CsvMappingRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import com.spendsense.backend.enums.TransactionType;

public record CsvPreviewResponse(UUID importId, String status, Instant expiresAt,
        int previewVersion, CsvMappingRequest mapping, List<String> headers, List<List<String>> sampleRows, Summary summary, List<Row> rows) {
    public record Summary(int totalRows, int validRows, int invalidRows, int possibleDuplicates, int needsReview) {}
    public record Row(int rowNumber, LocalDate date, String description, BigDecimal amount,
            TransactionType type, BigDecimal balance, String reference, String status, List<String> messages) {}
}
