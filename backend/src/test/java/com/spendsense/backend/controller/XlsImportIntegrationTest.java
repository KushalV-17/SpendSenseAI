package com.spendsense.backend.controller;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.service.*;
import com.spendsense.backend.dto.request.*;
import java.util.Map;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:xls-import;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.database-platform=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false"})
@AutoConfigureMockMvc
class XlsImportIntegrationTest {
 @Autowired MockMvc mvc;@Autowired UserAccountRepository users;@Autowired TransactionRepository transactions;@Autowired CsvImportService imports;@MockitoBean CurrentUserProvider current;
 @BeforeEach void owner(){when(current.getCurrentUser()).thenReturn(users.saveAndFlush(new UserAccount()));}
 MockMultipartFile fixture()throws Exception{try(var in=getClass().getResourceAsStream("/fixtures/synthetic-bank.xls")){return new MockMultipartFile("file","synthetic-bank.xls","application/vnd.ms-excel",in.readAllBytes());}}
 CsvMappingRequest mapping(){return new CsvMappingRequest("Date","Description",null,null,"Amount",null,null,"yyyy-MM-dd","Synthetic account");}
 @Test void uploadAndMapAreReadOnlyAndConfirmationIsRetrySafe()throws Exception{
  long before=transactions.count();mvc.perform(multipart("/api/v1/imports").file(fixture())).andExpect(status().isCreated()).andExpect(jsonPath("$.headers[0]").value("Date"));assertEquals(before,transactions.count());
  var uploaded=imports.upload(fixture());var preview=imports.map(uploaded.importId(),mapping());assertEquals(before,transactions.count());assertEquals("125.25",preview.rows().getFirst().amount().toPlainString());
  var request=new ConfirmImportRequest("xls-retry",preview.previewVersion(),true,false,Map.of());assertEquals(1,imports.confirm(preview.importId(),request).inserted());assertEquals(1,imports.confirm(preview.importId(),request).inserted());assertEquals(before+1,transactions.count());
  var repeated=imports.upload(fixture());var again=imports.map(repeated.importId(),mapping());assertEquals("EXACT_DUPLICATE",again.rows().getFirst().status());var result=imports.confirm(again.importId(),new ConfirmImportRequest("xls-again",again.previewVersion(),true,false,Map.of()));assertEquals(0,result.inserted());assertEquals(1,result.skipped());assertEquals(before+1,transactions.count());
 }
 @Test void crossFormatDuplicateRequiresExplicitDecision()throws Exception{
  var uploaded=imports.upload(fixture());var preview=imports.map(uploaded.importId(),mapping());imports.confirm(preview.importId(),new ConfirmImportRequest("xls-original",preview.previewVersion(),true,false,Map.of()));
  var csv=imports.upload(new MockMultipartFile("file","synthetic.csv","text/csv","Date,Description,Amount\n2026-11-02,Synthetic cafe,-125.25\n".getBytes()));var mapped=imports.map(csv.importId(),mapping());assertEquals("DUPLICATE_CANDIDATE",mapped.rows().getFirst().status());
  assertThrows(org.springframework.web.server.ResponseStatusException.class,()->imports.confirm(mapped.importId(),new ConfirmImportRequest("csv-match",mapped.previewVersion(),true,false,Map.of())));
 }
 @Test void rejectsFakeXlsAndUnsupportedXlsxWithoutLeakingInternalErrors()throws Exception{
  for(String name:new String[]{"fake.xls","fake.xlsx"})mvc.perform(multipart("/api/v1/imports").file(new MockMultipartFile("file",name,"application/vnd.ms-excel","Date,Description\n1,2".getBytes()))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isString());
 }
 @Test void bankReportRowsSurvivePersistenceMappingAndSafeRetries()throws Exception{
  byte[] bytes=com.spendsense.backend.fixtures.BankXlsFixture.bytes();var file=new MockMultipartFile("file","bank.xls","application/vnd.ms-excel",bytes);var uploaded=imports.upload(file);
  assertEquals(2,uploaded.summary().totalRows());assertFalse(uploaded.sampleRows().toString().contains("ACCOUNT METADATA"));
  var bankMapping=new CsvMappingRequest("Transaction Date","Transaction Remarks","Withdrawal Amount(INR)","Deposit Amount(INR)",null,"Balance(INR)",null,"dd/MM/yyyy","Synthetic bank account");
  var preview=imports.map(uploaded.importId(),bankMapping);assertEquals(14,preview.rows().getFirst().rowNumber());assertEquals(16,preview.rows().getLast().rowNumber());
  var result=imports.confirm(preview.importId(),new ConfirmImportRequest("bank-xls",preview.previewVersion(),true,false,Map.of()));assertEquals(2,result.inserted());
  var again=imports.upload(file);var repeated=imports.map(again.importId(),bankMapping);assertTrue(repeated.rows().stream().allMatch(row->row.status().equals("EXACT_DUPLICATE")));
 }

}
