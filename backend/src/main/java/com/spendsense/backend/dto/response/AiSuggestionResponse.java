package com.spendsense.backend.dto.response;

import java.util.UUID;

public record AiSuggestionResponse(String status, String message, Suggestion suggestion) {
    public record Suggestion(UUID categoryId, String categoryName, String reason, String confidence) {}
}
