package com.spendsense.backend.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.dto.request.*;
import com.spendsense.backend.dto.response.*;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.*;

@SpringBootTest(properties={"spring.datasource.url=${IMPORT_TEST_DATABASE_URL:jdbc:h2:mem:csv-confirm;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.driver-class-name=${IMPORT_TEST_DRIVER:org.h2.Driver}","spring.datasource.username=${IMPORT_TEST_USER:sa}","spring.datasource.password=",
    "spring.jpa.database-platform=${IMPORT_TEST_DIALECT:org.hibernate.dialect.H2Dialect}","spring.jpa.hibernate.ddl-auto=${IMPORT_TEST_DDL:create-drop}",
    "spring.flyway.enabled=${IMPORT_TEST_FLYWAY:false}"})
class CsvConfirmationIntegrationTest {
    @Autowired CsvImportService service;
    @Autowired UserAccountRepository users;
    @Autowired TransactionRepository transactions;
    @Autowired ImportBatchRepository batches;
    @Autowired ImportStagingRowRepository staging;
    @MockitoBean CurrentUserProvider provider;
    UserAccount owner;
    @BeforeEach void owner(){owner=users.saveAndFlush(new UserAccount());when(provider.getCurrentUser()).thenReturn(owner);}
    CsvPreviewResponse mapped(String text) {
        var upload=service.upload(new MockMultipartFile("file","synthetic.csv","text/csv",text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return service.map(upload.importId(),new CsvMappingRequest("Date","Description",null,null,"Amount",null,"Reference","yyyy-MM-dd","Synthetic savings"));
    }
    String csv(String reference,String amount){return "Date,Description,Amount,Reference\n2026-12-01,Test,"+amount+","+reference+"\n";}
    ConfirmImportRequest confirm(CsvPreviewResponse p,String key,Map<Integer,String> choices){return new ConfirmImportRequest(key,p.previewVersion(),true,true,choices);}
    @Test void confirmsAtomicallyAndRetriesReturnOriginalResultEvenAfterTransactionDeletion() {
        var preview=mapped(csv("REF-1","-10.50"));
        var request=confirm(preview,"key-1",Map.of());
        var result=service.confirm(preview.importId(),request);
        assertEquals(1,result.inserted());assertEquals(1,result.reviewRequired());
        assertEquals(result,service.confirm(preview.importId(),request));
        var rows=transactions.findAll().stream().filter(t->t.getOwner().getId().equals(owner.getId())).toList();
        assertEquals(1,rows.size());assertEquals("CSV_IMPORT",rows.getFirst().getSource().name());assertTrue(rows.getFirst().isNeedsReview());
        transactions.deleteById(rows.getFirst().getId());
        assertEquals(result,service.confirm(preview.importId(),request));
        var again=mapped(csv("REF-1","-10.50"));
        assertEquals("EXACT_DUPLICATE",again.rows().getFirst().status());
        var repeated=service.confirm(again.importId(),confirm(again,"key-2",Map.of()));
        assertEquals(0,repeated.inserted());assertEquals(1,repeated.skipped());
        assertEquals("CONFIRMED",service.detail(preview.importId()).status());
        assertEquals(2,service.history(0,20).totalElements());
        assertTrue(staging.findAllByBatch_IdOrderByRowNumberAsc(preview.importId()).stream().allMatch(r->r.getRawJson()==null));
    }
    @Test void rejectsStaleVersionsAndMismatchedIdempotencyWithoutPartialWrites() {
        var p=mapped(csv("REF-2","-20"));long count=transactions.count();
        assertEquals(409,assertThrows(ResponseStatusException.class,()->service.confirm(p.importId(),new ConfirmImportRequest("stale",p.previewVersion()+1,true,true,Map.of()))).getStatusCode().value());
        assertEquals(count,transactions.count());
        var request=confirm(p,"same-key",Map.of());service.confirm(p.importId(),request);
        assertThrows(ResponseStatusException.class,()->service.confirm(p.importId(),confirm(p,"different-key",Map.of())));
        assertThrows(ResponseStatusException.class,()->service.confirm(p.importId(),confirm(p,"same-key",Map.of(2,"SKIP"))));
        var other=mapped(csv("REF-3","-30"));
        assertThrows(ResponseStatusException.class,()->service.confirm(other.importId(),confirm(other,"same-key",Map.of())));
        assertEquals(count+1,transactions.count());
        assertThrows(ResponseStatusException.class,()->service.cancel(p.importId()));
    }
    @Test void requiresExplicitDecisionForAmbiguousFallbackAndReportsRejectedRows() {
        var first=mapped(csv("","-40"));service.confirm(first.importId(),confirm(first,"first",Map.of()));
        // Different file bytes with the same fallback identity must be reviewed, not silently discarded.
        var second=mapped(csv("","-40.00"));assertEquals("DUPLICATE_CANDIDATE",second.rows().getFirst().status());
        long count=transactions.count();
        assertThrows(ResponseStatusException.class,()->service.confirm(second.importId(),confirm(second,"second",Map.of())));
        assertEquals(count,transactions.count());
        assertEquals(1,service.confirm(second.importId(),confirm(second,"second",Map.of(2,"IMPORT"))).inserted());
        var bad=mapped("Date,Description,Amount,Reference\n2026-12-01,Valid,-5,R5\nbad,Invalid,0,R6\n");
        assertThrows(ResponseStatusException.class,()->service.confirm(bad.importId(),new ConfirmImportRequest("bad",bad.previewVersion(),true,false,Map.of())));
        var result=service.confirm(bad.importId(),confirm(bad,"bad",Map.of()));
        assertEquals(1,result.inserted());assertEquals(1,result.rejected());
    }
    @Test void exactReferenceDuplicatesAcrossFilesAreSkippedButReferenceConflictsNeedReview() {
        var p=mapped(csv("REF-4","-50"));service.confirm(p.importId(),confirm(p,"a",Map.of()));
        var duplicate=mapped(csv("REF-4","-50.00"));assertEquals("EXACT_DUPLICATE",duplicate.rows().getFirst().status());
        assertEquals(1,service.confirm(duplicate.importId(),confirm(duplicate,"b",Map.of())).skipped());
        var conflict=mapped(csv("REF-4","-51"));assertEquals("DUPLICATE_CANDIDATE",conflict.rows().getFirst().status());
        assertEquals(1,service.confirm(conflict.importId(),confirm(conflict,"c",Map.of(2,"SKIP"))).skipped());
    }
    @Test void rollsBackEarlierRowsWhenAnUnresolvedDuplicateIsEncounteredLater() {
        var known=mapped(csv("","-88"));service.confirm(known.importId(),confirm(known,"known",Map.of()));
        var mixed=mapped("Date,Description,Amount,Reference\n2026-12-02,Fresh,-99,NEW\n2026-12-01,Test,-88.00,\n");
        long count=transactions.count();
        assertThrows(ResponseStatusException.class,()->service.confirm(mixed.importId(),confirm(mixed,"mixed",Map.of())));
        assertEquals(count,transactions.count());assertEquals("PREVIEWED",service.detail(mixed.importId()).status());
        assertTrue(staging.findAllByBatch_IdOrderByRowNumberAsc(mixed.importId()).stream().allMatch(r->r.getOutcome().equals("PENDING")));
    }
    @Test void manualRowsWithoutAnAccountLabelAreConservativeCandidates() {
        transactions.saveAndFlush(new TransactionRecord(owner,java.time.LocalDate.of(2026,12,1),
            new java.math.BigDecimal("15.00"),com.spendsense.backend.enums.TransactionType.EXPENSE,"Test"));
        var preview=mapped(csv("","-15"));
        assertEquals("DUPLICATE_CANDIDATE",preview.rows().getFirst().status());
        assertThrows(ResponseStatusException.class,()->service.confirm(preview.importId(),confirm(preview,"manual",Map.of())));
        assertEquals(1,service.confirm(preview.importId(),confirm(preview,"manual",Map.of(2,"SKIP"))).skipped());
    }
    @Test void differentAccountLabelsDoNotCreateFalseDuplicates() {
        var p=mapped(csv("REF-ACCT","-9"));service.confirm(p.importId(),confirm(p,"acct1",Map.of()));
        var upload=service.upload(new MockMultipartFile("file","other.csv","text/csv",csv("REF-ACCT","-9").getBytes()));
        var other=service.map(upload.importId(),new CsvMappingRequest("Date","Description",null,null,"Amount",null,"Reference","yyyy-MM-dd","Other bank"));
        assertEquals("NEEDS_REVIEW",other.rows().getFirst().status());
        assertEquals(1,service.confirm(other.importId(),confirm(other,"acct2",Map.of())).inserted());
    }
    @Test void concurrentConfirmationsSerializeAndReturnOneRecordedResult() throws Exception {
        var p=mapped(csv("REF-5","-60"));var request=confirm(p,"concurrent",Map.of());long count=transactions.count();
        var pool=Executors.newFixedThreadPool(2);
        try {
            var one=pool.submit(()->service.confirm(p.importId(),request));var two=pool.submit(()->service.confirm(p.importId(),request));
            assertEquals(one.get(15,TimeUnit.SECONDS),two.get(15,TimeUnit.SECONDS));assertEquals(count+1,transactions.count());
        } finally {pool.shutdownNow();}
    }
    @Test void concurrentBatchesRecheckDuplicatesInsideTheOwnerLock() throws Exception {
        var one=mapped(csv("REF-TWO","-81"));var two=mapped(csv("REF-TWO","-81"));long count=transactions.count();
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(()->service.confirm(one.importId(),confirm(one,"two-a",Map.of())));
            var b=pool.submit(()->service.confirm(two.importId(),confirm(two,"two-b",Map.of())));
            var ar=a.get(15,TimeUnit.SECONDS);var br=b.get(15,TimeUnit.SECONDS);
            assertEquals(1,ar.inserted()+br.inserted());assertEquals(1,ar.skipped()+br.skipped());
            assertEquals(count+1,transactions.count());
        } finally {pool.shutdownNow();}
    }
    @Test void ownerAndAccountBoundariesPreventCrossOwnerConfirmationOrFalseExactMatches() {
        var p=mapped(csv("REF-6","-70"));
        var otherOwner=users.saveAndFlush(new UserAccount());when(provider.getCurrentUser()).thenReturn(otherOwner);
        assertThrows(com.spendsense.backend.exception.ResourceNotFoundException.class,()->service.confirm(p.importId(),confirm(p,"foreign",Map.of())));
        assertEquals(0,service.history(0,20).totalElements());
        var same=mapped(csv("REF-6","-70"));assertEquals("NEEDS_REVIEW",same.rows().getFirst().status());
        service.confirm(same.importId(),confirm(same,"owner-b",Map.of()));
        when(provider.getCurrentUser()).thenReturn(owner);
        assertEquals(1,service.confirm(p.importId(),confirm(p,"owner-a",Map.of())).inserted());
    }
}
