package com.spendsense.backend.service.impl;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import com.spendsense.backend.enums.TransactionType;

@Component
public class MerchantNormalizer {
    public record Merchant(String display,String key,String category,TransactionType type) {}
    private record Alias(String display,String category,TransactionType type) {}
    private static final Pattern UPI=Pattern.compile("(?i)^UPI/(?:(?:DR|CR|P2M|P2P)/)?[a-z0-9-]{6,}/([^/]{1,255})(?:/.*)?$");
    private static final Map<String,Alias> ALIASES;
    static {
        Map<String,Alias> aliases=new HashMap<>();
        alias(aliases,"Synthetic Grocer","Groceries",TransactionType.EXPENSE,"synth grocer","synthgrocer");
        alias(aliases,"Synthetic Cafe","Food & Dining",TransactionType.EXPENSE,"synth cafe","synthcafe");
        alias(aliases,"Synthetic Rides","Transportation",TransactionType.EXPENSE,"synth rides","synthrides");
        alias(aliases,"Synthetic Books","Shopping",TransactionType.EXPENSE,"synth books","synthbooks");
        alias(aliases,"Synthetic Payroll","Salary",TransactionType.INCOME,"synth payroll","synthpayroll");
        ALIASES=Map.copyOf(aliases);
    }
    private static void alias(Map<String,Alias> target,String display,String category,TransactionType type,String...variants) {
        Alias alias=new Alias(display,category,type);target.put(key(display),alias);
        for(String variant:variants)target.put(key(variant),alias);
    }
    public Merchant normalise(String description,String supplied) {
        String candidate=clean(supplied);
        if(candidate==null){
            String raw=clean(description);var matcher=UPI.matcher(raw==null?"":raw);
            if(matcher.matches())candidate=clean(matcher.group(1));
            else if(raw!=null&&ALIASES.containsKey(key(raw)))candidate=raw;
        }
        if(candidate==null)return new Merchant(null,null,null,null);
        Alias alias=ALIASES.get(key(candidate));
        if(alias!=null)return new Merchant(alias.display(),key(alias.display()),alias.category(),alias.type());
        if(candidate.length()>255)return new Merchant(null,null,null,null);
        String matchKey=key(candidate);
        return new Merchant(candidate,matchKey.length()<=255?matchKey:null,null,null);
    }
    public Merchant aliasForKey(String key){Alias alias=ALIASES.get(key);return alias==null?null:new Merchant(alias.display(),key,alias.category(),alias.type());}
    public static String key(String text){return Normalizer.normalize(text,Normalizer.Form.NFKC).strip().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    private static String clean(String text){if(text==null||text.isBlank())return null;return Normalizer.normalize(text,Normalizer.Form.NFKC).strip().replaceAll("\\s+"," ");}
}
