package com.spendsense.backend.service.impl;

import com.spendsense.backend.service.AiCategoryProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;

/** A deliberately synthetic test adapter. It never makes a network call. */
@Component
public class LocalAiCategoryProvider implements AiCategoryProvider {
    private final String mode;
    private final ObjectMapper json;
    public LocalAiCategoryProvider(@Value("${app.ai.mode:disabled}") String mode, ObjectMapper json) {
        if (!mode.equals("disabled") && !mode.equals("mock")) throw new IllegalArgumentException("AI mode must be disabled or mock; external providers are not configured");
        this.mode=mode; this.json=json;
    }
    public boolean enabled(){return mode.equals("mock");}
    public String suggest(Input input) {
        if (!enabled() || !input.merchant().equals("synthetic cafe")) return null;
        return input.categories().stream().filter(c->c.categoryName().equals("Food & Dining")).findFirst()
            .map(c->json.writeValueAsString(Map.of("categoryId",c.categoryId().toString(),"categoryName",c.categoryName(),
                "reason","Synthetic mock example; confirm the category yourself.","confidence",new java.math.BigDecimal("0.750")))).orElse(null);
    }
}
