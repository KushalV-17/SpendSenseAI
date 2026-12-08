package com.spendsense.backend.service;

import java.util.List;
import java.util.UUID;

/** No ledger identifiers, amounts, bank references or raw statement rows cross this boundary. */
public interface AiCategoryProvider {
    record AllowedCategory(UUID categoryId, String categoryName) {}
    record Input(String merchant, List<AllowedCategory> categories) {}
    boolean enabled();
    String suggest(Input input) throws Exception;
}
