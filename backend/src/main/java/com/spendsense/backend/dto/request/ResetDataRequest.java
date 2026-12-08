package com.spendsense.backend.dto.request;

import jakarta.validation.constraints.*;

public record ResetDataRequest(@NotNull @AssertTrue Boolean backupConfirmed,@NotBlank String confirmation) {}
