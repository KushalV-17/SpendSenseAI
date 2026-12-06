package com.spendsense.backend.service.impl;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.TransactionType;
import com.spendsense.backend.dto.response.MerchantRuleResponse;
import com.spendsense.backend.exception.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.*;
@Service
public class MerchantRuleServiceImpl implements MerchantRuleService {
    private final MerchantRuleRepository rules;private final UserAccountRepository users;private final CurrentUserProvider current;
    public MerchantRuleServiceImpl(MerchantRuleRepository rules,UserAccountRepository users,CurrentUserProvider current){this.rules=rules;this.users=users;this.current=current;}
    @Transactional
    public void save(UserAccount owner,String matchKey,String merchant,TransactionType type,Category category){
        if(matchKey==null||matchKey.isBlank()||matchKey.length()>255||merchant==null||merchant.isBlank()||category==null)throw new BusinessRuleException("Saving a rule requires a merchant and category");
        users.lockById(owner.getId()).orElseThrow();
        String key=matchKey;
        var rule=rules.findByOwner_IdAndMerchantKeyAndType(owner.getId(),key,type);
        if(rule.isPresent())rule.get().correct(merchant,category);
        else {
            if(rules.countByOwner_Id(owner.getId())>=200)throw new BusinessRuleException("Remove an existing merchant rule before adding another (limit 200)");
            rules.save(new MerchantRule(owner,key,merchant,type,category));
        }
    }
    @Transactional(readOnly=true)
    public List<MerchantRuleResponse> list(){return rules.findAllByOwner_IdOrderByMerchantKeyAscTypeAsc(current.getCurrentUser().getId()).stream()
        .map(r->new MerchantRuleResponse(r.getId(),r.getMerchantDisplay(),r.getType(),r.getCategory().getId(),r.getCategory().getName(),r.getMerchantKey())).toList();}
    @Transactional
    public void delete(UUID id){UUID owner=current.getCurrentUser().getId();users.lockById(owner).orElseThrow();rules.delete(rules.findByIdAndOwner_Id(id,owner).orElseThrow(()->new ResourceNotFoundException("Merchant rule not found")));}
}
