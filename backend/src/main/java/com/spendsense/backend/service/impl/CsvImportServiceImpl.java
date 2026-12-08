package com.spendsense.backend.service.impl;

import java.time.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.type.TypeReference;
import com.spendsense.backend.dto.request.*;
import com.spendsense.backend.dto.response.*;
import com.spendsense.backend.dto.response.CsvPreviewResponse.Row;
import com.spendsense.backend.dto.response.CsvPreviewResponse.Summary;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.CsvImportService;
import com.spendsense.backend.service.CurrentUserProvider;

@Service
public class CsvImportServiceImpl implements CsvImportService {
    private static final List<String> DRAFT = List.of("UPLOADED","PREVIEWED");
    private final Clock clock;
    private final CurrentUserProvider user;
    private final CsvParser parser;
    private final CsvPreviewMapper mapper;
    private final ImportBatchRepository batches;
    private final ImportStagingRowRepository staging;
    private final UserAccountRepository users;
    private final TransactionRepository transactions;
    private final com.spendsense.backend.service.CategorisationService categorisation;
    private final ObjectMapper json;
    private final jakarta.persistence.EntityManager em;
    public CsvImportServiceImpl(CurrentUserProvider user,CsvParser parser,CsvPreviewMapper mapper,Clock clock,
            ImportBatchRepository batches,ImportStagingRowRepository staging,UserAccountRepository users,
            TransactionRepository transactions,ObjectMapper json,jakarta.persistence.EntityManager em,com.spendsense.backend.service.CategorisationService categorisation) {
        this.user=user;this.parser=parser;this.mapper=mapper;this.clock=clock;this.batches=batches;
        this.staging=staging;this.users=users;this.transactions=transactions;this.json=json;this.em=em;this.categorisation=categorisation;
    }
    @Transactional
    public CsvPreviewResponse upload(MultipartFile file) {
        var csv=parser.parse(file);
        UserAccount owner=lockOwner();
        if(batches.countByOwner_IdAndStatusInAndExpiresAtAfter(owner.getId(),DRAFT,clock.instant())>=5)
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Cancel an earlier preview or wait for expiry");
        String name=file.getOriginalFilename().replace('\\','/');name=name.substring(name.lastIndexOf('/')+1);
        if(name.length()>255)name=name.substring(name.length()-255);
        String fileHash;
        try {fileHash=hash(file.getBytes());}catch(java.io.IOException e){throw CsvParser.bad("Unable to read statement");}
        var batch=batches.saveAndFlush(new ImportBatch(owner,name,fileHash,write(csv.headers()),csv.rows().size(),clock.instant().plus(Duration.ofMinutes(30))));
        var rows=new ArrayList<ImportStagingRow>();
        for(int i=0;i<csv.rows().size();i++)rows.add(new ImportStagingRow(batch,csv.rowNumbers().get(i),write(csv.rows().get(i))));
        staging.saveAllAndFlush(rows);
        return render(batch,rows);
    }
    @Transactional
    public CsvPreviewResponse preview(UUID id) {
        UserAccount owner=lockOwner();var batch=owned(id,owner.getId());available(batch);
        return render(batch,staging.findAllByBatch_IdOrderByRowNumberAsc(id));
    }
    @Transactional
    public CsvPreviewResponse map(UUID id,CsvMappingRequest mapping) {
        UserAccount owner=lockOwner();var batch=owned(id,owner.getId());mutable(batch);
        if(mapping.accountLabel()==null || mapping.accountLabel().isBlank())throw CsvParser.bad("Enter an account label before mapping");
        var raw=staging.findAllByBatch_IdOrderByRowNumberAsc(id);
        var csv=new CsvParser.Parsed(readStrings(batch.getHeadersJson()),raw.stream().map(r->readStrings(r.getRawJson())).toList(),raw.stream().map(ImportStagingRow::getRowNumber).toList());
        var rows=mapper.map(csv,mapping);
        String account=mapping.accountLabel().trim();
        // Canonicalise account whitespace/case for both identity scope and mapping identity.
        var canonical=new CsvMappingRequest(mapping.dateColumn(),mapping.descriptionColumn(),column(mapping.debitColumn()),column(mapping.creditColumn()),
            column(mapping.amountColumn()),column(mapping.balanceColumn()),column(mapping.referenceColumn()),mapping.dateFormat(),normalise(account));
        batch.mapped(write(canonical),hash(write(canonical)),account);
        for(int i=0;i<rows.size();i++) {
            Row row=rows.get(i);
            raw.get(i).mapped(write(row),row.status().equals("INVALID")?null:fingerprint(account,row),
                row.reference()==null?null:hash(normalise(account)+"\n"+row.reference().trim()));
        }
        staging.flush();
        return render(batch,raw);
    }
    @Transactional
    public ImportResult confirm(UUID id,ConfirmImportRequest request) {
        UserAccount owner=lockOwner();var batch=owned(id,owner.getId());
        Map<Integer,String> decisions=request.decisions()==null?Map.of():new TreeMap<>(request.decisions());
        String requestHash=hash(write(List.of(request.previewVersion(),request.acknowledgeReview(),request.acceptRejectedRows(),decisions)));
        if(batch.getStatus().equals("CONFIRMED")) {
            if(Objects.equals(batch.getIdempotencyKey(),request.idempotencyKey()) && Objects.equals(batch.getRequestHash(),requestHash))
                return json.readValue(batch.getResultJson(),ImportResult.class);
            throw conflict("This batch is already confirmed; retry with the original key and choices");
        }
        mutable(batch);
        if(!batch.getStatus().equals("PREVIEWED") || batch.getPreviewVersion()!=request.previewVersion())
            throw conflict("Preview changed or has not been mapped. Review the latest mapping first");
        if(batches.findByOwner_IdAndIdempotencyKey(owner.getId(),request.idempotencyKey()).isPresent())
            throw conflict("Idempotency key is already used by another import");
        var raw=staging.findAllByBatch_IdOrderByRowNumberAsc(id);
        var rows=evaluate(batch,raw);
        Set<Integer> numbers=new HashSet<>();rows.forEach(r->numbers.add(r.rowNumber()));
        for(var choice:decisions.entrySet())if(!numbers.contains(choice.getKey()) || (choice.getValue()==null || !Set.of("IMPORT","SKIP").contains(choice.getValue())))
            throw CsvParser.bad("Each decision must identify a preview row and be IMPORT or SKIP");
        if(rows.stream().anyMatch(r->r.status().equals("INVALID")) && !request.acceptRejectedRows())
            throw conflict("Acknowledge that invalid rows will be rejected");
        if(!request.acknowledgeReview() && rows.stream().anyMatch(r->!Set.of("INVALID","EXACT_DUPLICATE").contains(r.status()) && !"SKIP".equals(decisions.get(r.rowNumber()))))
            throw conflict("Acknowledge that imported rows need category/type review");
        int inserted=0,skipped=0,rejected=0,reviewRequired=0;
        var rules=categorisation.prepare(owner.getId());
        int descriptionColumn=readStrings(batch.getHeadersJson()).indexOf(json.readValue(batch.getMappingJson(),CsvMappingRequest.class).descriptionColumn());
        for(int i=0;i<rows.size();i++) {
            Row row=rows.get(i);String decision=decisions.get(row.rowNumber());
            if(row.status().equals("INVALID")) {
                if("IMPORT".equals(decision))throw conflict("Invalid rows cannot be imported");
                raw.get(i).finish("REJECTED");rejected++;continue;
            }
            if(row.status().equals("EXACT_DUPLICATE")) {
                if("IMPORT".equals(decision))throw conflict("Exact known duplicates cannot be imported again");
                raw.get(i).finish("SKIPPED");skipped++;continue;
            }
            if(row.status().equals("DUPLICATE_CANDIDATE") && decision==null)
                throw conflict("Choose IMPORT or SKIP for every possible duplicate, then confirm again");
            if("SKIP".equals(decision)){raw.get(i).finish("SKIPPED");skipped++;continue;}
            var transaction=new TransactionRecord(owner,row.date(),row.amount(),row.type(),readStrings(raw.get(i).getRawJson()).get(descriptionColumn));
            transaction.imported(id,batch.getAccountLabel(),raw.get(i).getFingerprint(),raw.get(i).getReferenceHash());
            categorisation.apply(transaction,false,rules);
            if(transaction.isNeedsReview())reviewRequired++;
            transactions.save(transaction);raw.get(i).finish("INSERTED");inserted++;
        }
        var result=new ImportResult(id,"CONFIRMED",inserted,skipped,rejected,reviewRequired);
        batch.completed(request.idempotencyKey(),requestHash,write(result),clock.instant());
        transactions.flush();staging.flush();batches.flush();
        return result;
    }
    @Transactional
    public void cancel(UUID id) {
        var owner=lockOwner();var batch=owned(id,owner.getId());mutable(batch);
        batch.close("CANCELLED");staging.deleteAllByBatch_Id(id);
    }
    @Transactional(readOnly=true)
    public ImportBatchResponse detail(UUID id) {return metadata(owned(id,user.getCurrentUser().getId()));}
    @Transactional(readOnly=true)
    public ImportHistoryResponse history(int page,int size) {
        if(page<0||size<1||size>100)throw CsvParser.bad("Page must be non-negative; size must be 1–100");
        var result=batches.findAllByOwner_Id(user.getCurrentUser().getId(),PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"createdAt").and(Sort.by("id"))));
        return new ImportHistoryResponse(result.getContent().stream().map(this::metadata).toList(),page,size,result.getTotalElements(),result.getTotalPages());
    }
    @Scheduled(fixedDelay=60000)
    @Transactional
    public void cleanup() {
        var expired=batches.findTop100ByStatusInAndExpiresAtBeforeOrderByCreatedAtAsc(DRAFT,clock.instant());
        expired.stream().map(b->b.getOwner().getId()).distinct().sorted(Comparator.comparing(UUID::toString))
            .forEach(id->users.lockById(id).orElseThrow());
        for(var candidate:expired) {
            em.refresh(candidate,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
            if(DRAFT.contains(candidate.getStatus()) && !candidate.getExpiresAt().isAfter(clock.instant())) {
                candidate.close("EXPIRED");staging.deleteAllByBatch_Id(candidate.getId());
            }
        }
    }
    private UserAccount lockOwner(){return users.lockById(user.getCurrentUser().getId()).orElseThrow(()->new ResourceNotFoundException("Owner not found"));}
    private ImportBatch owned(UUID id,UUID owner){return batches.findByIdAndOwner_Id(id,owner).orElseThrow(()->new ResourceNotFoundException("Import not found"));}
    private void available(ImportBatch batch){if(Set.of("CANCELLED","EXPIRED").contains(batch.getStatus()) || (DRAFT.contains(batch.getStatus())&&!batch.getExpiresAt().isAfter(clock.instant())))throw new ResourceNotFoundException("Import preview not found or expired");}
    private void mutable(ImportBatch batch){available(batch);if(batch.getStatus().equals("CONFIRMED"))throw conflict("Confirmed imports are immutable; edit individual transactions instead");}
    private ImportBatchResponse metadata(ImportBatch batch){
        String state=DRAFT.contains(batch.getStatus())&&!batch.getExpiresAt().isAfter(clock.instant())?"EXPIRED":batch.getStatus();
        return new ImportBatchResponse(batch.getId(),batch.getFileName(),state,batch.getTotalRows(),batch.getCreatedAt(),batch.getConfirmedAt(),batch.getResultJson()==null?null:json.readValue(batch.getResultJson(),ImportResult.class));
    }
    private CsvPreviewResponse render(ImportBatch batch,List<ImportStagingRow> raw) {
        var rows=batch.getPreviewVersion()==0?List.<Row>of():evaluate(batch,raw);
        int invalid=count(rows,"INVALID"),duplicates=count(rows,"DUPLICATE_CANDIDATE")+count(rows,"EXACT_DUPLICATE"),review=count(rows,"NEEDS_REVIEW");
        var sample=raw.stream().limit(5).filter(r->r.getRawJson()!=null).map(r->readStrings(r.getRawJson())).toList();
        return new CsvPreviewResponse(batch.getId(),batch.getStatus(),batch.getExpiresAt(),batch.getPreviewVersion(),batch.getMappingJson()==null?null:json.readValue(batch.getMappingJson(),CsvMappingRequest.class),readStrings(batch.getHeadersJson()),sample,
            new Summary(batch.getTotalRows(),rows.size()-invalid-duplicates-review,invalid,duplicates,review),rows);
    }
    private List<Row> evaluate(ImportBatch batch,List<ImportStagingRow> raw) {
        List<Row> base=raw.stream().map(r->json.readValue(r.getPreviewJson(),Row.class)).toList();
        if(batch.getStatus().equals("CONFIRMED"))return base;
        List<Row> valid=base.stream().filter(r->!r.status().equals("INVALID")).toList();
        if(valid.isEmpty())return base;
        Set<String> fps=new HashSet<>(),refs=new HashSet<>();
        raw.forEach(r->{if(r.getFingerprint()!=null)fps.add(r.getFingerprint());if(r.getReferenceHash()!=null)refs.add(r.getReferenceHash());});
        if(refs.isEmpty())refs.add("no-reference");
        UUID owner=batch.getOwner().getId();
        var receipts=staging.matchingReceipts(owner,refs,fps);
        Set<String> knownFp=new HashSet<>(),knownRefs=new HashSet<>(),knownPayloads=new HashSet<>(),knownFileRows=new HashSet<>();
        for(var receipt:receipts){knownFp.add(receipt.getFingerprint());if(receipt.getReferenceHash()!=null){knownRefs.add(receipt.getReferenceHash());knownPayloads.add(receipt.getReferenceHash()+receipt.getFingerprint());}}
        for(var receipt:staging.fileReceipts(owner,batch.getFileHash(),batch.getMappingHash()))knownFileRows.add(receipt.getRowNumber()+":"+receipt.getFingerprint());
        var dates=valid.stream().map(Row::date).distinct().toList();var amounts=valid.stream().map(Row::amount).distinct().toList();
        for(var transaction:transactions.findAllByOwner_IdAndTransactionDateInAndAmountIn(owner,dates,amounts)){
            if(transaction.getAccountLabel()==null || transaction.getAccountLabel().isBlank() || normalise(transaction.getAccountLabel()).equals(normalise(batch.getAccountLabel()))) {
                knownFp.add(fingerprint(batch.getAccountLabel(),new Row(0,transaction.getTransactionDate(),transaction.getDescriptionOriginal(),
                    transaction.getAmount(),transaction.getType(),null,null,"",List.of())));
            }
        }
        Set<String> seenRefs=new HashSet<>(),seenPayloads=new HashSet<>(),seenFp=new HashSet<>();var result=new ArrayList<Row>();
        for(int i=0;i<raw.size();i++){
            Row row=base.get(i);var staged=raw.get(i);
            if(row.status().equals("INVALID")){result.add(row);continue;}
            String fp=staged.getFingerprint(),ref=staged.getReferenceHash();
            boolean exact=knownFileRows.contains(row.rowNumber()+":"+fp) || (ref!=null && (knownPayloads.contains(ref+fp)||seenPayloads.contains(ref+fp)));
            boolean possible=!exact && (knownFp.contains(fp)||seenFp.contains(fp)||(ref!=null&&(knownRefs.contains(ref)||seenRefs.contains(ref))));
            if(ref!=null){seenRefs.add(ref);seenPayloads.add(ref+fp);}seenFp.add(fp);
            if(exact)result.add(status(row,"EXACT_DUPLICATE","Known imported row or repeated reference/payload; will be skipped"));
            else if(possible)result.add(status(row,"DUPLICATE_CANDIDATE","Possible same-account match. Explicitly choose IMPORT or SKIP"));
            else result.add(row);
        }
        return List.copyOf(result);
    }
    private Row status(Row row,String status,String message){return new Row(row.rowNumber(),row.date(),row.description(),row.amount(),row.type(),row.balance(),row.reference(),status,List.of(message));}
    private int count(List<Row> rows,String status){return (int)rows.stream().filter(r->r.status().equals(status)).count();}
    private String fingerprint(String account,Row row){return hash(write(List.of(normalise(account),"INR",row.date().toString(),row.amount().toPlainString(),row.type().name(),normalise(row.description()))));}
    private static String normalise(String text){return Normalizer.normalize(text,Normalizer.Form.NFKC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);}
    private String column(String value){return value==null||value.isBlank()?null:value;}
    private String write(Object value){return json.writeValueAsString(value);}
    private List<String> readStrings(String value){return json.readValue(value,new TypeReference<List<String>>(){});}
    private static String hash(String value){return hash(value.getBytes(StandardCharsets.UTF_8));}
    private static String hash(byte[] value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));}catch(Exception e){throw new IllegalStateException("SHA-256 unavailable");}}
    private ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
}
