package com.spendsense.backend.dto.request;

import jakarta.validation.constraints.Size;

import jakarta.validation.constraints.NotBlank;

public record CsvMappingRequest(
        @NotBlank String dateColumn, @NotBlank String descriptionColumn,
        String debitColumn, String creditColumn, String amountColumn,
        String balanceColumn, String referenceColumn, @NotBlank String dateFormat,
        @NotBlank @Size(max=120) String accountLabel) {
}
