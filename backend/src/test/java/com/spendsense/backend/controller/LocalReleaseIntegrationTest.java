package com.spendsense.backend.controller;

import java.util.*;
import java.math.BigDecimal;
import java.time.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.*;
import com.spendsense.backend.service.impl.DataManagementService;
import com.spendsense.backend.dto.request.*;

@SpringBootTest(properties={"spring.datasource.url=${RELEASE_TEST_DATABASE_URL:jdbc:h2:mem:release;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}","spring.datasource.driver-class-name=${RELEASE_TEST_DRIVER:org.h2.Driver}","spring.datasource.username=${RELEASE_TEST_USER:sa}","spring.datasource.password=","spring.jpa.database-platform=${RELEASE_TEST_DIALECT:org.hibernate.dialect.H2Dialect}","spring.jpa.hibernate.ddl-auto=${RELEASE_TEST_DDL:create-drop}","spring.flyway.enabled=${RELEASE_TEST_FLYWAY:false}","app.data.allow-reset=true"})
@AutoConfigureMockMvc
class LocalReleaseIntegrationTest {
 @Autowired MockMvc mvc;@Autowired TransactionRepository transactions;@Autowired UserAccountRepository users;@Autowired CategoryRepository categories;@Autowired ImportBatchRepository batches;@Autowired ImportStagingRowRepository staging;
 @Autowired DataManagementService data;@Autowired CsvImportService imports;@Autowired TransactionService ledger;@Autowired ReportingService reports;
 @MockitoSpyBean JdbcTemplate jdbc;
 @MockitoBean CurrentUserProvider current;
 UserAccount owner,other;Category custom;TransactionRecord row;
 @BeforeEach void fixture(){owner=users.saveAndFlush(new UserAccount());other=users.saveAndFlush(new UserAccount());when(current.getCurrentUser()).thenReturn(owner);custom=categories.saveAndFlush(new Category(owner,"Release fixture",CategoryType.EXPENSE));row=transactions.saveAndFlush(new TransactionRecord(owner,custom,LocalDate.of(2026,11,1),new BigDecimal("9999999999999999.99"),TransactionType.EXPENSE,"Synthetic export"));transactions.saveAndFlush(new TransactionRecord(other,LocalDate.of(2026,11,1),BigDecimal.ONE,TransactionType.INCOME,"Other private owner"));}
 @Test void exportHasExactDecimalsAndOnlyCurrentOwner()throws Exception{
  mvc.perform(get("/api/v1/data/export")).andExpect(status().isOk()).andExpect(header().string("Cache-Control","no-store")).andExpect(header().string("Content-Disposition","attachment; filename=\"spendsense-ledger.json\""))
   .andExpect(jsonPath("$.transactions.length()").value(1)).andExpect(jsonPath("$.transactions[0].amount").value("9999999999999999.99")).andExpect(jsonPath("$.transactions[0].description").value("Synthetic export"));
  mvc.perform(get("/api/v1/data/export?from=2026-12-01&to=2026-12-31")).andExpect(jsonPath("$.transactions.length()").value(0));
  mvc.perform(get("/api/v1/data/export?from=2026-12-01")).andExpect(status().isBadRequest());
 }
 @Test void crossSiteAndRebindingRequestsAreRejectedBeforeMutation()throws Exception{
  for(String origin:List.of("https://evil.example","null","http://localhost:9999","http://127.0.0.1:5173@evil.example"))mvc.perform(post("/api/v1/data/reset").header("Origin",origin).contentType("application/json").content("{\"backupConfirmed\":true,\"confirmation\":\"DELETE MY LOCAL DATA\"}")).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/data/export").with(req->{req.setServerName("rebound.example");return req;})).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/data/export").header("Sec-Fetch-Site","cross-site")).andExpect(status().isForbidden());
  mvc.perform(get("/api/v1/data/status").header("Origin","http://127.0.0.1:5173")).andExpect(status().isOk()).andExpect(header().string("X-Content-Type-Options","nosniff"));
  assertTrue(transactions.findById(row.getId()).isPresent());
 }
 @Test void pathParametersCannotBypassLocalAccessChecks()throws Exception{
  mvc.perform(get("/api;ignored/v1/data/export").header("Origin","https://evil.example")).andExpect(status().isForbidden());
  mvc.perform(get("/api;ignored/v1/data/export").with(req->{req.setServerName("rebound.example");return req;})).andExpect(status().isForbidden());
  mvc.perform(get("/actuator;ignored/health").header("Sec-Fetch-Site","cross-site")).andExpect(status().isForbidden());
 }
 @Test void resetRequiresExactBackupConfirmationAndPreservesOthers()throws Exception{
  var batch=batches.saveAndFlush(new ImportBatch(owner,"synthetic.csv","0".repeat(64),"[\"a\",\"b\"]",1,Instant.now().plusSeconds(1800)));staging.saveAndFlush(new ImportStagingRow(batch,2,"[\"1\",\"2\"]"));
  Category shared=categories.saveAndFlush(new Category(null,"Shared "+UUID.randomUUID(),CategoryType.BOTH));
  mvc.perform(post("/api/v1/data/reset").contentType("application/json").content("{\"backupConfirmed\":false,\"confirmation\":\"DELETE MY LOCAL DATA\"}")).andExpect(status().isBadRequest());
  mvc.perform(post("/api/v1/data/reset").contentType("application/json").content("{\"backupConfirmed\":true,\"confirmation\":\"wrong\"}")).andExpect(status().isBadRequest());assertTrue(transactions.existsById(row.getId()));
  mvc.perform(post("/api/v1/data/reset").contentType("application/json").content("{\"backupConfirmed\":true,\"confirmation\":\"DELETE MY LOCAL DATA\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.transactions").value(0));
  assertFalse(transactions.existsById(row.getId()));assertFalse(batches.existsById(batch.getId()));assertFalse(categories.existsById(custom.getId()));assertTrue(categories.existsById(shared.getId()));assertTrue(users.existsById(owner.getId()));
  assertEquals(1,transactions.count((root,q,cb)->cb.equal(root.get("owner").get("id"),other.getId())));
 }
 @Test void resetRollsBackAllDeletesWhenFinalStepFails(){
  doThrow(new org.springframework.dao.DataIntegrityViolationException("Synthetic final-step failure")).when(jdbc).update(eq("delete from categories where user_id=?"),eq(owner.getId()));
  assertThrows(org.springframework.dao.DataIntegrityViolationException.class,()->data.reset(new ResetDataRequest(true,"DELETE MY LOCAL DATA")));
  assertTrue(transactions.existsById(row.getId()));assertTrue(categories.existsById(custom.getId()));
 }
 @Test void fullManualCsvReportingAndExportJourney(){
  transactions.deleteById(row.getId());
  var manual=ledger.create(new CreateTransactionRequest(LocalDate.of(2026,11,1),new BigDecimal("1000.00"),TransactionType.INCOME,"Synthetic income",null,null,null,null));
  var uploaded=imports.upload(new MockMultipartFile("file","synthetic.csv","text/csv","Date,Description,Debit,Credit\n02-11-2026,Synthetic purchase,125.25,0.00".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
  var preview=imports.map(uploaded.importId(),new CsvMappingRequest("Date","Description","Debit","Credit",null,null,null,"dd-MM-yyyy","Synthetic account"));
  var confirm=new ConfirmImportRequest("release-"+UUID.randomUUID(),preview.previewVersion(),true,false,Map.of());
  assertEquals(1,imports.confirm(uploaded.importId(),confirm).inserted());assertEquals(1,imports.confirm(uploaded.importId(),confirm).inserted());
  var result=reports.overview(new ReportQuery(LocalDate.of(2026,11,1),LocalDate.of(2026,11,30),"INR"));
  assertEquals("1000.00",result.totals().income());assertEquals("125.25",result.totals().expenses());assertEquals("874.75",result.totals().netSavings());assertEquals("87.48",result.totals().savingsRate());
  assertEquals(2,data.export(null,null).transactions().size());assertTrue(transactions.existsById(manual.id()));
  assertTrue(staging.findAllByBatch_IdOrderByRowNumberAsc(uploaded.importId()).stream().allMatch(r->r.getRawJson()==null));
 }
 @Test @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="RUN_LOAD_TEST",matches="true")
 void measuresSyntheticReportingLoad(){
  transactions.deleteById(row.getId());
  var ids=new ArrayList<Integer>();for(int i=0;i<10000;i++)ids.add(i);
  jdbc.batchUpdate("insert into transactions (id,user_id,transaction_date,amount,currency,type,description_original,categorisation_source,needs_review,source,created_at,updated_at) values (?,?,DATE '2026-11-15',?,'INR',?,'Synthetic load','UNRESOLVED',true,'MANUAL',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",ids,500,(ps,i)->{ps.setObject(1,UUID.randomUUID());ps.setObject(2,owner.getId());ps.setBigDecimal(3,new BigDecimal(i%5==0?"100.01":"10.01"));ps.setString(4,i%5==0?"INCOME":"EXPENSE");});
  var query=new ReportQuery(LocalDate.of(2026,11,1),LocalDate.of(2026,11,30),"INR");
  reports.overview(query);var times=new long[20];
  for(int i=0;i<times.length;i++){long start=System.nanoTime();var report=reports.overview(query);assertEquals("200020.00",report.totals().income());assertEquals("80080.00",report.totals().expenses());assertEquals("119940.00",report.totals().netSavings());assertEquals(10000,report.totals().transactionCount());times[i]=(System.nanoTime()-start)/1_000_000;}
  Arrays.sort(times);System.out.println("SYNTHETIC_LOAD rows=10000 overviewRuns=20 medianMs="+times[10]+" p95Ms="+times[18]+" maxMs="+times[19]);
 }

}
