package com.spendsense.backend.service.impl;

import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.dto.response.AiSuggestionResponse;
import com.spendsense.backend.exception.ResourceNotFoundException;
import jakarta.annotation.PreDestroy;

@Service
public class AiSuggestionService {
    private final TransactionRepository transactions;
    private final CategoryRepository categories;
    private final CurrentUserProvider current;
    private final AiCategoryProvider provider;
    private final AiSuggestionValidator validator;
    private final long timeout;
    private final ThreadPoolExecutor executor=new ThreadPoolExecutor(2,2,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(8),r->{var t=new Thread(r,"category-suggestion");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(AiSuggestionService.class);
    public AiSuggestionService(TransactionRepository transactions,CategoryRepository categories,CurrentUserProvider current,AiCategoryProvider provider,AiSuggestionValidator validator,@Value("${app.ai.timeout-ms:1000}") long timeout){
        this.transactions=transactions;this.categories=categories;this.current=current;this.provider=provider;this.validator=validator;this.timeout=Math.max(50,Math.min(timeout,5000));
    }
    @Transactional(readOnly=true)
    public AiSuggestionResponse suggest(UUID id){
        var owner=current.getCurrentUser();var row=transactions.findByIdAndOwner_Id(id,owner.getId()).orElseThrow(()->new ResourceNotFoundException("Transaction not found"));
        if(row.getCategorisationSource()==CategorisationSource.MANUAL&&row.getCategory()!=null)return result("PROTECTED","This category was manually confirmed. Edit it explicitly to make a correction.");
        if(!provider.enabled())return result("DISABLED","AI suggestions are disabled. Manual review and automatic rules remain available.");
        if(row.getType()!=TransactionType.INCOME&&row.getType()!=TransactionType.EXPENSE)return result("UNSUPPORTED_TYPE","Confirm the transaction type before requesting a category suggestion.");
        String merchant=sanitise(row.getMerchantNormalised());
        if(merchant.isBlank())return result("INSUFFICIENT_CONTEXT","No safe merchant context is available. Choose a category manually.");
        var allowed=categories.findAvailableForOwner(owner.getId()).stream().filter(c->c.getType()==CategoryType.BOTH||c.getType().name().equals(row.getType().name()))
            .map(c->new AiCategoryProvider.AllowedCategory(c.getId(),c.getName())).toList();
        if(allowed.isEmpty())return result("NO_SUGGESTION","No compatible categories are available.");
        Future<String> task=null;long start=System.nanoTime();String outcome="UNAVAILABLE";
        try {
            task=executor.submit(()->provider.suggest(new AiCategoryProvider.Input(merchant,allowed)));
            String raw=task.get(timeout,TimeUnit.MILLISECONDS);
            if(raw==null){outcome="NO_SUGGESTION";return result(outcome,"No suggestion available. Choose a category manually.");}
            var suggestion=validator.validate(raw,allowed);outcome="SUGGESTED";
            return new AiSuggestionResponse(outcome,"Optional suggestion only. It has not changed this transaction.",suggestion);
        } catch(InterruptedException e){Thread.currentThread().interrupt();return result("UNAVAILABLE","Suggestion unavailable. Manual review is still available.");}
        catch(Exception e){return result("UNAVAILABLE","Suggestion unavailable. Manual review is still available.");}
        finally{if(task!=null&&!task.isDone())task.cancel(true);LOG.info("Category suggestion outcome={} durationMs={}",outcome,TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));}
    }
    public static String sanitise(String value){
        if(value==null)return "";
        return Arrays.stream(value.toLowerCase(Locale.ROOT).replaceAll("\\S*[@\\d]\\S*"," ").split("\\s+"))
            .filter(word->word.matches("[\\p{L}]{2,24}")).limit(8).collect(java.util.stream.Collectors.joining(" "));
    }
    private AiSuggestionResponse result(String status,String message){return new AiSuggestionResponse(status,message,null);}
    @PreDestroy public void close(){executor.shutdownNow();}
}
