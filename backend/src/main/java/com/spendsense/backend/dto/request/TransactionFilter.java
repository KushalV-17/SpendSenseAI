package com.spendsense.backend.dto.request;

import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.UUID;
import com.spendsense.backend.enums.TransactionType;
import com.spendsense.backend.enums.TransactionSource;

public record TransactionFilter(@DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, TransactionType type,
        UUID categoryId, String merchant, TransactionSource source, Boolean needsReview,
        String search, Integer page, Integer size, String sort, Boolean uncategorised, String currency, Boolean merchantExact, Boolean merchantMissing) {}
