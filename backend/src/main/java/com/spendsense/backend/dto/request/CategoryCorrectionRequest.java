package com.spendsense.backend.dto.request;
import java.util.UUID;
import jakarta.validation.constraints.Size;
public record CategoryCorrectionRequest(UUID categoryId,@Size(max=255) String merchant,boolean saveRule) {}
