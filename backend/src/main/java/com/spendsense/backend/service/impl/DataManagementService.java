package com.spendsense.backend.service.impl;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.jpa.domain.Specification;
import com.spendsense.backend.entity.TransactionRecord;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.CurrentUserProvider;
import com.spendsense.backend.dto.request.ResetDataRequest;

@Service
public class DataManagementService {
    private final TransactionRepository transactions;private final UserAccountRepository users;private final CurrentUserProvider current;private final JdbcTemplate jdbc;private final boolean resetEnabled;private final Clock clock;
    public record ExportRow(UUID id,LocalDate transactionDate,String amount,String currency,String type,String description,String merchant,UUID categoryId,String categoryName,String categorisationSource,String confidence,boolean needsReview,String source,String accountLabel,String notes,Instant createdAt,Instant updatedAt){}
    public record LedgerExport(int version,Instant exportedAt,String scope,LocalDate from,LocalDate to,List<ExportRow> transactions){}
    public record DataStatus(boolean resetEnabled,long transactions,long imports,long rules,long customCategories){}
    public DataManagementService(TransactionRepository transactions,UserAccountRepository users,CurrentUserProvider current,JdbcTemplate jdbc,@Value("${app.data.allow-reset:false}")boolean resetEnabled,Clock clock){this.transactions=transactions;this.users=users;this.current=current;this.jdbc=jdbc;this.resetEnabled=resetEnabled;this.clock=clock;}
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public LedgerExport export(LocalDate from,LocalDate to){
        if((from==null)!=(to==null)||from!=null&&(from.isAfter(to)||from.getYear()<1900||to.getYear()>9998))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Provide an ordered from/to pair, or omit both for the whole ledger");
        UUID owner=current.getCurrentUser().getId();Specification<TransactionRecord> spec=(root,query,cb)->{
            var scoped=cb.equal(root.get("owner").get("id"),owner);return from==null?scoped:cb.and(scoped,cb.between(root.get("transactionDate"),from,to));};
        if(transactions.count(spec)>25000)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Export is limited to 25000 records per download. Choose a smaller date range, or use a database backup for the full dataset.");
        var output=new ArrayList<ExportRow>();int page=0;Page<TransactionRecord> batch;
        do{batch=transactions.findAll(spec,PageRequest.of(page++,500,Sort.by("transactionDate").and(Sort.by("id"))));for(var t:batch){var c=t.getCategory();output.add(new ExportRow(t.getId(),t.getTransactionDate(),t.getAmount().setScale(2).toPlainString(),t.getCurrency(),t.getType().name(),t.getDescriptionOriginal(),t.getMerchantNormalised(),c==null?null:c.getId(),c==null?null:c.getName(),t.getCategorisationSource().name(),t.getCategorisationConfidence()==null?null:t.getCategorisationConfidence().toPlainString(),t.isNeedsReview(),t.getSource().name(),t.getAccountLabel(),t.getNotes(),t.getCreatedAt(),t.getUpdatedAt()));}}while(batch.hasNext());
        return new LedgerExport(1,clock.instant(),"Current owner's ledger only; not a database backup or import receipt archive",from,to,List.copyOf(output));
    }
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public DataStatus status(){UUID id=current.getCurrentUser().getId();return new DataStatus(resetEnabled,count("transactions",id),count("import_batches",id),count("merchant_rules",id),count("categories",id));}
    @Transactional
    public DataStatus reset(ResetDataRequest request){
        if(!resetEnabled)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Data reset is disabled. Back up the database, then explicitly enable APP_ALLOW_DATA_RESET to use this local workflow.");
        if(request==null||!Boolean.TRUE.equals(request.backupConfirmed())||!"DELETE MY LOCAL DATA".equals(request.confirmation()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Confirm your backup and type DELETE MY LOCAL DATA exactly");
        UUID owner=current.getCurrentUser().getId();users.lockById(owner).orElseThrow();
        jdbc.update("delete from transactions where user_id=?",owner);
        jdbc.update("delete from merchant_rules where user_id=?",owner);
        jdbc.update("delete from import_staging_rows where batch_id in (select id from import_batches where user_id=?)",owner);
        jdbc.update("delete from import_batches where user_id=?",owner);
        jdbc.update("delete from categories where user_id=?",owner);
        return new DataStatus(resetEnabled,0,0,0,0);
    }
    private long count(String table,UUID id){return jdbc.queryForObject("select count(*) from "+table+" where user_id=?",Long.class,id);}
}
