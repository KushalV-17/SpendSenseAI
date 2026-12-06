package com.spendsense.backend.controller;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.spendsense.backend.dto.request.*;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.*;

@SpringBootTest(properties={"spring.datasource.url=${RULE_TEST_DATABASE_URL:jdbc:h2:mem:categorisation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.driver-class-name=${RULE_TEST_DRIVER:org.h2.Driver}","spring.datasource.username=${RULE_TEST_USER:sa}","spring.datasource.password=",
    "spring.jpa.database-platform=${RULE_TEST_DIALECT:org.hibernate.dialect.H2Dialect}","spring.jpa.hibernate.ddl-auto=${RULE_TEST_DDL:create-drop}","spring.flyway.enabled=${RULE_TEST_FLYWAY:false}"})
@AutoConfigureMockMvc
class CategorisationIntegrationTest {
    @Autowired TransactionService service;
    @Autowired MerchantRuleService rules;
    @Autowired CsvImportService imports;
    @Autowired TransactionRepository transactions;
    @Autowired UserAccountRepository users;
    @Autowired CategoryRepository categories;
    @Autowired MerchantRuleRepository ruleRepo;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @MockitoBean CurrentUserProvider provider;
    UserAccount owner;
    @BeforeEach void setup(){
        owner=users.saveAndFlush(new UserAccount());when(provider.getCurrentUser()).thenReturn(owner);
        seed("Groceries",CategoryType.EXPENSE);seed("Shopping",CategoryType.EXPENSE);seed("Salary",CategoryType.INCOME);
        seed("Food & Dining",CategoryType.EXPENSE);seed("Transportation",CategoryType.EXPENSE);
        seed("Rent & Housing",CategoryType.EXPENSE);seed("Bills & Utilities",CategoryType.EXPENSE);
    }
    Category seed(String name,CategoryType type){
        var found=categories.findAllByOwnerIsNullAndSystemDefaultTrueAndArchivedFalseOrderByNameAsc().stream().filter(c->c.getName().equals(name)&&c.getType()==type).findFirst();
        if(found.isPresent())return found.get();
        var category=categories.saveAndFlush(new Category(null,name,type));
        jdbc.update("update categories set is_system_default=true where id=?",category.getId());return categories.findById(category.getId()).orElseThrow();
    }
    com.spendsense.backend.dto.response.TransactionResponse create(String description,TransactionType type){return service.create(new CreateTransactionRequest(LocalDate.of(2026,12,1),new BigDecimal("50.00"),type,description,null,null,null,null));}
    @Test void classifiesKnownExamplesPreservesRawAndLeavesUnknownUnresolved(){
        String raw="  UPI/DR/123456789012/SYNTH GROCER/fake@bank/note  ";
        var known=create(raw,TransactionType.EXPENSE);
        assertEquals(raw,known.description());assertEquals("Synthetic Grocer",known.merchant());assertEquals("Groceries",known.categoryName());
        assertEquals(CategorisationSource.MERCHANT_RULE,known.categorisationSource());assertEquals(new BigDecimal("0.950"),known.categorisationConfidence());assertFalse(known.needsReview());
        var unknown=create("UPI/DR/123456789012/Unknown Merchant/fake@bank",TransactionType.EXPENSE);
        assertNull(unknown.categoryId());assertTrue(unknown.needsReview());assertEquals(CategorisationSource.UNRESOLVED,unknown.categorisationSource());
        var refund=create("Synthetic Grocer",TransactionType.REFUND);assertEquals(TransactionType.REFUND,refund.type());assertNull(refund.categoryId());
    }
    @Test void safeKeywordMatchesRemainReviewableAndTypesAreNeverInferredFromNarration(){
        var keyword=create("SYNTHETIC RENT DECEMBER",TransactionType.EXPENSE);
        assertEquals("Rent & Housing",keyword.categoryName());assertEquals(CategorisationSource.KEYWORD_RULE,keyword.categorisationSource());assertTrue(keyword.needsReview());
        assertEquals(new BigDecimal("0.800"),keyword.categorisationConfidence());
        assertNull(create("SYNTHETIC RENT DECEMBER",TransactionType.INCOME).categoryId());
        assertNull(create("Real rent for a house",TransactionType.EXPENSE).categoryId());
    }
    @Test void userRulesOverrideAliasesWhileManualSelectionsStayProtected(){
        var original=create("Synthetic Grocer",TransactionType.EXPENSE);var shopping=seed("Shopping",CategoryType.EXPENSE);
        var corrected=service.correctCategory(original.id(),new CategoryCorrectionRequest(shopping.getId(),"synthgrocer",true));
        assertTrue(corrected.manualLocked());assertEquals(CategorisationSource.MANUAL,corrected.categorisationSource());
        var later=create("UPI/DR/FAKE12345/SYNTH GROCER/fake@bank",TransactionType.EXPENSE);
        assertEquals("Shopping",later.categoryName());assertEquals(CategorisationSource.USER_RULE,later.categorisationSource());
        assertEquals(new BigDecimal("1.000"),later.categorisationConfidence());
        var grocery=seed("Groceries",CategoryType.EXPENSE);
        service.correctCategory(later.id(),new CategoryCorrectionRequest(grocery.getId(),"Synthetic Grocer",true));
        assertEquals("Shopping",service.recategorise(original.id(),false).categoryName());
        var forced=service.recategorise(original.id(),true);assertEquals("Groceries",forced.categoryName());assertFalse(forced.manualLocked());
        assertEquals(1,rules.list().size());
        rules.delete(rules.list().getFirst().id());assertTrue(rules.list().isEmpty());
        assertEquals(CategorisationSource.MERCHANT_RULE,create("Synthetic Grocer",TransactionType.EXPENSE).categorisationSource());
    }
    @Test void correctionsAndReusableRulesAreOwnerAndTypeScoped(){
        var target=create("UPI/DR/FAKE12345/Unknown Seller/fake@bank",TransactionType.EXPENSE);
        var salary=seed("Salary",CategoryType.INCOME);
        assertThrows(com.spendsense.backend.exception.BusinessRuleException.class,()->service.correctCategory(target.id(),new CategoryCorrectionRequest(salary.getId(),"Unknown Seller",true)));
        assertTrue(rules.list().isEmpty());
        var other=users.saveAndFlush(new UserAccount());var privateCategory=categories.saveAndFlush(new Category(other,"Private",CategoryType.EXPENSE));
        assertThrows(com.spendsense.backend.exception.ResourceNotFoundException.class,()->service.correctCategory(target.id(),new CategoryCorrectionRequest(privateCategory.getId(),"Unknown Seller",true)));
        var groceries=seed("Groceries",CategoryType.EXPENSE);
        service.correctCategory(target.id(),new CategoryCorrectionRequest(groceries.getId(),"Unknown Seller",true));
        var saved=rules.list().getFirst();
        assertNull(create("UPI/CR/FAKE12345/Unknown Seller/fake@bank",TransactionType.INCOME).categoryId());
        when(provider.getCurrentUser()).thenReturn(other);
        assertTrue(rules.list().isEmpty());assertNull(create("UPI/DR/FAKE12345/Unknown Seller/fake@bank",TransactionType.EXPENSE).categoryId());
        assertThrows(com.spendsense.backend.exception.ResourceNotFoundException.class,()->rules.delete(saved.id()));
        assertThrows(com.spendsense.backend.exception.ResourceNotFoundException.class,()->service.correctCategory(target.id(),new CategoryCorrectionRequest(groceries.getId(),"Unknown Seller",false)));
    }
    @Test void learnedMerchantCorrectionMatchesTheOriginalUpiMerchantLater(){
        var first=create("UPI/DR/FAKE12345/ODD SHOP NAME/fake@bank",TransactionType.EXPENSE);
        var grocery=seed("Groceries",CategoryType.EXPENSE);
        service.correctCategory(first.id(),new CategoryCorrectionRequest(grocery.getId(),"Friendly Grocer",true));
        var later=create("UPI/DR/FAKE98765/ODD SHOP NAME/otherfake@bank",TransactionType.EXPENSE);
        assertEquals("Friendly Grocer",later.merchant());assertEquals("Groceries",later.categoryName());
        assertEquals(CategorisationSource.USER_RULE,later.categorisationSource());
        var shopping=seed("Shopping",CategoryType.EXPENSE);
        service.correctCategory(later.id(),new CategoryCorrectionRequest(shopping.getId(),"Friendly Grocer",true));
        assertEquals("Shopping",create("UPI/DR/FAKE45678/ODD SHOP NAME/fake@bank",TransactionType.EXPENSE).categoryName());
        assertEquals(1,rules.list().size());assertEquals("odd shop name",rules.list().getFirst().matchMerchant());
    }
    @Test void correctionKeepsAnExplicitMerchantsEstablishedIdentity(){
        String raw="UPI/DR/FAKE12345/SYNTH GROCER/fake@bank";
        var first=service.create(new CreateTransactionRequest(LocalDate.of(2026,12,1),new BigDecimal("50.00"),TransactionType.EXPENSE,raw,"Synthetic Cafe",null,null,null));
        var shopping=seed("Shopping",CategoryType.EXPENSE);
        service.correctCategory(first.id(),new CategoryCorrectionRequest(shopping.getId(),"Friendly Cafe",true));
        var later=service.create(new CreateTransactionRequest(LocalDate.of(2026,12,2),new BigDecimal("50.00"),TransactionType.EXPENSE,raw,"Synthetic Cafe",null,null,null));
        assertEquals("Shopping",later.categoryName());assertEquals("Friendly Cafe",later.merchant());
        assertEquals("Groceries",create(raw,TransactionType.EXPENSE).categoryName());
        assertEquals("synthetic cafe",rules.list().getFirst().matchMerchant());
    }
    @Test void expandedUnicodeKeysDoNotRollBackCsvConfirmation(){
        String merchant="a".repeat(254)+"İ";
        var upload=imports.upload(new MockMultipartFile("file","unicode.csv","text/csv",("Date,Description,Amount\n2026-12-01,UPI/DR/FAKE12345/"+merchant+"/fake@bank,-10.00\n").getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        var preview=imports.map(upload.importId(),new CsvMappingRequest("Date","Description",null,null,"Amount",null,null,"yyyy-MM-dd","Unicode account"));
        var result=imports.confirm(upload.importId(),new ConfirmImportRequest("unicode",preview.previewVersion(),true,true,Map.of()));
        assertEquals(1,result.inserted());assertEquals(1,result.reviewRequired());
        var imported=transactions.findAll().stream().filter(t->t.getOwner().getId().equals(owner.getId())).findFirst().orElseThrow();
        assertEquals(merchant,imported.getMerchantNormalised());assertNull(imported.getMerchantMatchKey());assertNull(imported.getCategory());
    }
    @Test void concurrentRerunNeverOverwritesAManualCorrection() throws Exception {
        var target=create("Synthetic Grocer",TransactionType.EXPENSE);var shopping=seed("Shopping",CategoryType.EXPENSE);
        var pool=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var correction=pool.submit(()->service.correctCategory(target.id(),new CategoryCorrectionRequest(shopping.getId(),"Synthetic Grocer",false)));
            var rerun=pool.submit(()->service.recategorise(target.id(),false));
            correction.get(15,java.util.concurrent.TimeUnit.SECONDS);rerun.get(15,java.util.concurrent.TimeUnit.SECONDS);
            var result=service.findById(target.id());assertEquals("Shopping",result.categoryName());assertTrue(result.manualLocked());
        } finally {pool.shutdownNow();}
    }
    @Test void archivedRuleTargetsRemainUnresolvedRatherThanFallingThroughToAnAlias(){
        var custom=categories.saveAndFlush(new Category(owner,"Personal groceries",CategoryType.EXPENSE));
        var target=create("Synthetic Grocer",TransactionType.EXPENSE);
        service.correctCategory(target.id(),new CategoryCorrectionRequest(custom.getId(),"Synthetic Grocer",true));
        jdbc.update("update categories set is_archived=true where id=?",custom.getId());
        var later=create("Synthetic Grocer",TransactionType.EXPENSE);assertNull(later.categoryId());assertTrue(later.needsReview());
    }
    @Test void confirmedCsvUsesRulesAndPreservesTheExactRawDescriptionCell(){
        String raw="  UPI/DR/FAKE12345/SYNTH GROCER/fake@bank  ";
        var upload=imports.upload(new MockMultipartFile("file","synthetic.csv","text/csv",("Date,Description,Amount\n2026-12-01,\""+raw+"\",-50.00\n").getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        var preview=imports.map(upload.importId(),new CsvMappingRequest("Date","Description",null,null,"Amount",null,null,"yyyy-MM-dd","Synthetic account"));
        var result=imports.confirm(upload.importId(),new ConfirmImportRequest("rules-csv",preview.previewVersion(),true,true,Map.of()));
        assertEquals(1,result.inserted());assertEquals(0,result.reviewRequired());
        var imported=transactions.findAll().stream().filter(t->t.getOwner().getId().equals(owner.getId())).findFirst().orElseThrow();
        assertEquals(raw,imported.getDescriptionOriginal());assertEquals(TransactionSource.CSV_IMPORT,imported.getSource());
        assertEquals(CategorisationSource.MERCHANT_RULE,imported.getCategorisationSource());
    }
    @Test void httpReviewEndpointsAndUncategorisedFilterExposeProvenance() throws Exception {
        var transaction=create("UPI/DR/FAKE12345/Unknown Seller/fake@bank",TransactionType.EXPENSE);
        mvc.perform(get("/api/v1/transactions").param("uncategorised","true")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        var category=seed("Groceries",CategoryType.EXPENSE);
        mvc.perform(post("/api/v1/transactions/{id}/category",transaction.id()).contentType("application/json").content("{\"categoryId\":\""+category.getId()+"\",\"merchant\":\"Unknown Seller\",\"saveRule\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.manualLocked").value(true)).andExpect(jsonPath("$.categorisationConfidence").value(1));
        mvc.perform(post("/api/v1/transactions/{id}/recategorise",transaction.id())).andExpect(status().isOk()).andExpect(jsonPath("$.categorisationSource").value("MANUAL"));
        mvc.perform(get("/api/v1/transactions").param("uncategorised","true")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/merchant-rules")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }
}
