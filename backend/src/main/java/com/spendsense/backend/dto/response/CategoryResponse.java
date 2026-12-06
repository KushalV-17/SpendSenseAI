package com.spendsense.backend.dto.response;
import java.util.UUID;
import com.spendsense.backend.enums.CategoryType;
public record CategoryResponse(UUID id, String name, CategoryType type) {}
