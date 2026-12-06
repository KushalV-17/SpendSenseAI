package com.spendsense.backend.service.impl;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.CategorisationService;

@Service
@Transactional(readOnly=true)
public class CategorisationServiceImpl implements CategorisationService {
    private final MerchantNormalizer normalizer;
    private final MerchantRuleRepository rules;
    private final CategoryRepository categories;
    public CategorisationServiceImpl(MerchantNormalizer normalizer,MerchantRuleRepository rules,CategoryRepository categories){this.normalizer=normalizer;this.rules=rules;this.categories=categories;}
    public RuleContext prepare(UUID owner){return new RuleContext(owner,rules.findAllByOwner_IdOrderByMerchantKeyAscTypeAsc(owner),categories.findAvailableForOwner(owner));}
    public void apply(TransactionRecord row,boolean overrideManual){apply(row,overrideManual,prepare(row.getOwner().getId()));}
    public void apply(TransactionRecord row,boolean overrideManual,RuleContext context){
        if(!context.owner().equals(row.getOwner().getId()))throw new IllegalArgumentException("Rule context owner mismatch");
        var merchant=normalizer.normalise(row.getDescriptionOriginal(),row.getMerchantNormalised());
        row.setMerchantNormalised(merchant.display());
        if(row.getMerchantMatchKey()==null)row.setMerchantMatchKey(merchant.key());
        String key=row.getMerchantMatchKey();
        if(row.getCategorisationSource()==CategorisationSource.MANUAL && row.getCategory()!=null && !overrideManual)return;
        if(key!=null){
            var rule=context.rules().stream().filter(r->r.getMerchantKey().equals(key)&&r.getType()==row.getType()).findFirst();
            if(rule.isPresent()){
                Category category=rule.get().getCategory();
                if(usable(category,row)){row.setMerchantNormalised(rule.get().getMerchantDisplay());row.categorised(category,CategorisationSource.USER_RULE,new BigDecimal("1.000"),row.getType()==TransactionType.UNKNOWN);}
                else unresolved(row);
                return;
            }
            var alias=normalizer.aliasForKey(key);
            if(alias!=null && alias.type()==row.getType()){
                Category category=systemCategory(context,alias.category(),row);
                if(category!=null){row.categorised(category,CategorisationSource.MERCHANT_RULE,new BigDecimal("0.950"),false);return;}
            }
        }
        String description=MerchantNormalizer.key(row.getDescriptionOriginal());
        String category=null;
        if(row.getType()==TransactionType.INCOME && description.matches("synthetic salary(?:\\s.*)?"))category="Salary";
        if(row.getType()==TransactionType.EXPENSE && description.matches("synthetic rent(?:\\s.*)?"))category="Rent & Housing";
        if(row.getType()==TransactionType.EXPENSE && description.matches("synthetic utility(?:\\s.*)?"))category="Bills & Utilities";
        if(category!=null){
            Category match=systemCategory(context,category,row);
            if(match!=null){row.categorised(match,CategorisationSource.KEYWORD_RULE,new BigDecimal("0.800"),true);return;}
        }
        unresolved(row);
    }
    private Category systemCategory(RuleContext context,String name,TransactionRecord row){return context.categories().stream().filter(c->c.getOwner()==null&&c.isSystemDefault()&&c.getName().equals(name)&&usable(c,row)).findFirst().orElse(null);}
    private boolean usable(Category category,TransactionRecord row){return !category.isArchived() && (category.getOwner()==null||category.getOwner().getId().equals(row.getOwner().getId()))
        && !(row.getType()==TransactionType.INCOME&&category.getType()==CategoryType.EXPENSE)
        && !(row.getType()==TransactionType.EXPENSE&&category.getType()==CategoryType.INCOME);}
    private void unresolved(TransactionRecord row){row.categorised(null,CategorisationSource.UNRESOLVED,null,true);}
}
