package com.spendsense.backend.dto.request;
import java.util.Map;
import jakarta.validation.constraints.*;
public record ConfirmImportRequest(@NotBlank @Size(max=120) String idempotencyKey,
        @Min(1) int previewVersion, boolean acknowledgeReview, boolean acceptRejectedRows,
        Map<Integer,String> decisions) {}
