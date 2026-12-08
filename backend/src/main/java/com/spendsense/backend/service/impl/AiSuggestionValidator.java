package com.spendsense.backend.service.impl;

import java.math.BigDecimal;
import java.util.List;
import com.spendsense.backend.dto.response.AiSuggestionResponse.Suggestion;
import com.spendsense.backend.service.AiCategoryProvider.AllowedCategory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.core.StreamReadFeature;

@Component
public class AiSuggestionValidator {
    private final JsonMapper json=JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    public Suggestion validate(String raw,List<AllowedCategory> allowed) {
        if(raw==null||raw.length()>2048)throw new IllegalArgumentException("Invalid suggestion");
        var node=json.readTree(raw);
        if(!node.isObject()||node.size()!=4||!node.has("categoryId")||!node.has("categoryName")||!node.has("reason")||!node.has("confidence"))throw new IllegalArgumentException("Invalid schema");
        if(!node.get("categoryId").isString()||!node.get("categoryName").isString()||!node.get("reason").isString()||!node.get("confidence").isNumber())throw new IllegalArgumentException("Invalid types");
        String id=node.get("categoryId").asString(),name=node.get("categoryName").asString(),reason=node.get("reason").asString();
        var category=allowed.stream().filter(c->c.categoryId().toString().equals(id)&&c.categoryName().equals(name)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown category"));
        BigDecimal confidence=node.get("confidence").decimalValue();
        if(confidence.compareTo(BigDecimal.ZERO)<0||confidence.compareTo(BigDecimal.ONE)>0||reason.isBlank()||reason.length()>240||reason.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Invalid content");
        return new Suggestion(category.categoryId(),category.categoryName(),reason,confidence.setScale(3,java.math.RoundingMode.HALF_UP).toPlainString());
    }
}
