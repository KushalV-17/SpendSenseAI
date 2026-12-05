package com.spendsense.backend.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.spendsense.backend.enums.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateTransactionRequest(
		@NotNull LocalDate transactionDate,
		@NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 16, fraction = 2) BigDecimal amount,
		@NotNull TransactionType type,
		@NotBlank String description,
		@Size(max = 255) String merchant,
		UUID categoryId,
		@Size(max = 120) String accountLabel,
		String notes) {}
