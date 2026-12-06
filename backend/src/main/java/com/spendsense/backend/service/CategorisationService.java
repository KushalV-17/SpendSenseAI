package com.spendsense.backend.service;
import java.util.*;
import com.spendsense.backend.entity.*;
public interface CategorisationService {
    record RuleContext(UUID owner,List<MerchantRule> rules,List<Category> categories) {}
    RuleContext prepare(UUID owner);
    void apply(TransactionRecord transaction,boolean overrideManual);
    void apply(TransactionRecord transaction,boolean overrideManual,RuleContext context);
}
