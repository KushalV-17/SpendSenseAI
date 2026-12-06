package com.spendsense.backend.service;
import java.util.*;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.dto.response.MerchantRuleResponse;
import com.spendsense.backend.enums.TransactionType;
public interface MerchantRuleService {
    void save(UserAccount owner,String matchKey,String merchant,TransactionType type,Category category);
    List<MerchantRuleResponse> list();
    void delete(UUID id);
}
