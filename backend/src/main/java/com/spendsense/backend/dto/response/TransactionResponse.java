package com.spendsense.backend.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.spendsense.backend.enums.CategorisationSource;
import com.spendsense.backend.enums.TransactionSource;
import com.spendsense.backend.enums.TransactionType;

public record TransactionResponse(
		UUID id,
		LocalDate transactionDate,
		BigDecimal amount,
		String currency,
		TransactionType type,
		String description,
		String merchant,
		UUID categoryId,
		String categoryName,
		CategorisationSource categorisationSource,
		boolean needsReview,
		TransactionSource source,
		String accountLabel,
		String notes,
		Instant createdAt,
		Instant updatedAt, BigDecimal categorisationConfidence, boolean manualLocked) {}
