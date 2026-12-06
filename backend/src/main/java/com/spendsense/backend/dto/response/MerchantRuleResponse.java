package com.spendsense.backend.dto.response;
import java.util.UUID;
import com.spendsense.backend.enums.TransactionType;
public record MerchantRuleResponse(UUID id,String merchant,TransactionType type,UUID categoryId,String categoryName,String matchMerchant) {}
