package com.spendsense.backend.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import com.spendsense.backend.dto.request.*;
import com.spendsense.backend.dto.response.ReportingResponse.*;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.*;

@SpringBootTest(properties={"spring.datasource.url=${REPORT_TEST_DATABASE_URL:jdbc:h2:mem:reporting;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.driver-class-name=${REPORT_TEST_DRIVER:org.h2.Driver}","spring.datasource.username=${REPORT_TEST_USER:sa}","spring.datasource.password=",
    "spring.jpa.database-platform=${REPORT_TEST_DIALECT:org.hibernate.dialect.H2Dialect}","spring.jpa.hibernate.ddl-auto=${REPORT_TEST_DDL:create-drop}","spring.flyway.enabled=${REPORT_TEST_FLYWAY:false}"})
@AutoConfigureMockMvc
class ReportingIntegrationTest {
    @TestConfiguration static class Config {
        @Bean @Primary Clock reportClock(){return Clock.fixed(Instant.parse("2026-03-31T19:00:00Z"),ZoneOffset.UTC);}
    }
    @Autowired ReportingService service;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean ReportingRepository reportingRepository;
    @Autowired TransactionService ledger;
    @Autowired CsvImportService imports;
    @Autowired TransactionRepository transactions;
    @Autowired UserAccountRepository users;
    @Autowired CategoryRepository categories;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @MockitoBean CurrentUserProvider provider;
    UserAccount owner;
    Category salary,grocery;
    final ReportQuery november=new ReportQuery(LocalDate.of(2026,11,1),LocalDate.of(2026,11,30),"INR");
    @BeforeEach void fixture(){
        owner=users.saveAndFlush(new UserAccount());when(provider.getCurrentUser()).thenReturn(owner);
        salary=categories.saveAndFlush(new Category(owner,"Reporting salary",CategoryType.INCOME));
        grocery=categories.saveAndFlush(new Category(owner,"Reporting grocery",CategoryType.EXPENSE));
        row(owner,"2026-11-01","1000.10",TransactionType.INCOME,salary,"Employer",false,"Savings");
        row(owner,"2026-11-30","500.20",TransactionType.INCOME,null,"Employer",true,"Savings");
        row(owner,"2026-11-01","100.05",TransactionType.EXPENSE,grocery,"Market",false,"Savings");
        row(owner,"2026-11-15","200.10",TransactionType.EXPENSE,grocery,"market",true,"Savings");
        row(owner,"2026-11-30","50.25",TransactionType.EXPENSE,null,null,false,null);
        row(owner,"2026-11-07","20.00",TransactionType.REFUND,grocery,"Market",false,"Savings");
        row(owner,"2026-11-08","999.99",TransactionType.TRANSFER,null,"Transfer",false,"Wallet");
        row(owner,"2026-11-09","15.00",TransactionType.REVERSAL,null,"Market",false,"Savings");
        row(owner,"2026-11-10","77.77",TransactionType.UNKNOWN,null,null,false,null);
        var usd=row(owner,"2026-11-15","9999.99",TransactionType.EXPENSE,grocery,"Other currency",false,"USD account");
        jdbc.update("update transactions set currency='USD' where id=?",usd.getId());
        row(users.saveAndFlush(new UserAccount()),"2026-11-10","99999.00",TransactionType.INCOME,null,null,true,null);
        row(owner,"2026-10-01","2000.00",TransactionType.INCOME,salary,"Employer",false,"Savings");
        row(owner,"2026-10-31","1000.00",TransactionType.EXPENSE,grocery,"Market",false,"Savings");
        row(owner,"2026-12-01","10.00",TransactionType.EXPENSE,null,null,true,null);
    }
    TransactionRecord row(UserAccount user,String date,String amount,TransactionType type,Category category,String merchant,boolean review,String account){
        var row=new TransactionRecord(user,category,LocalDate.parse(date),new BigDecimal(amount),type,"Synthetic reporting fixture");
        row.setMerchantNormalised(merchant);row.setNeedsReview(review);row.setAccountLabel(account);return transactions.saveAndFlush(row);
    }
    @Test void overviewMatchesIndependentlyCalculatedTotalsAndDisclosesCoverage(){
        var result=service.overview(november);var t=result.totals();
        assertEquals("1500.30",t.income());assertEquals("350.40",t.expenses());assertEquals("20.00",t.refunds());
        assertEquals("330.40",t.netExpensesAfterRefunds());assertEquals("1149.90",t.netSavings());assertEquals("1149.90",t.netCashFlow());assertEquals("76.64",t.savingsRate());
        assertEquals("999.99",t.transfers());assertEquals("15.00",t.reversals());assertEquals("77.77",t.unknownAmount());
        assertEquals(9,t.transactionCount());assertEquals(2,t.needsReviewCount());assertEquals(5,t.uncategorisedCount());
        assertEquals(9,t.incomeCount()+t.expenseCount()+t.refundCount()+t.transferCount()+t.reversalCount()+t.unknownCount());
        assertEquals(7,result.coverage().observedTransactionDays());assertEquals(30,result.coverage().calendarDays());assertFalse(result.coverage().complete());
        assertEquals(LocalDate.of(2026,11,1),result.coverage().firstTransactionDate());assertEquals(LocalDate.of(2026,11,30),result.coverage().lastTransactionDate());
        assertEquals(Map.of("USD",1L),result.coverage().otherCurrencies());assertEquals(List.of("Savings","Wallet"),result.coverage().observedAccounts());
        assertEquals(2,result.coverage().unlabelledAccountTransactions());assertTrue(result.refundAdjustmentNotice().contains("not used"));
    }
    @Test void categoryAndMerchantBucketsReconcileAndHaveExactLedgerDrilldowns(){
        var expenses=service.expenses(november);assertEquals("350.40",expenses.totalAmount());assertEquals(2,expenses.categories().size());
        assertEquals(new BigDecimal("350.40"),expenses.categories().stream().map(b->new BigDecimal(b.amount())).reduce(BigDecimal.ZERO,BigDecimal::add));
        assertEquals("300.15",expenses.categories().getFirst().amount());assertEquals("85.66",expenses.categories().getFirst().percentage());
        var income=service.income(november);assertEquals("1500.30",income.totalAmount());assertEquals("1500.30",income.sources().getFirst().amount());
        var merchants=service.merchants(november,1);assertEquals("market",merchants.merchants().getFirst().merchantKey());assertEquals("300.15",merchants.merchants().getFirst().amount());assertEquals("50.25",merchants.remainderAmount());assertEquals(1,merchants.remainderCount());
        var filter=new TransactionFilter(november.from(),november.to(),TransactionType.EXPENSE,null,"market",null,null,null,0,100,null,null,"INR",true,null);
        var listed=ledger.list(filter);assertEquals(2,listed.totalElements());assertEquals(new BigDecimal("300.15"),listed.content().stream().map(r->r.amount()).reduce(BigDecimal.ZERO,BigDecimal::add));
        var missing=ledger.list(new TransactionFilter(november.from(),november.to(),TransactionType.EXPENSE,null,null,null,null,null,0,100,null,null,"INR",null,true));
        assertEquals(1,missing.totalElements());assertEquals(new BigDecimal("50.25"),missing.content().getFirst().amount());
        var top=service.topExpenses(november,2);assertEquals(List.of("200.10","100.05"),top.transactions().stream().map(ExpenseItem::amount).toList());assertEquals("50.25",top.remainderAmount());
    }
    @Test void monthlyTotalsReconcileAndEmptyMonthsAreFilled(){
        var trend=service.trend(new ReportQuery(november.from(),LocalDate.of(2027,1,31),null));
        assertEquals(List.of("2026-11","2026-12","2027-01"),trend.months().stream().map(Month::month).toList());
        assertEquals("360.40",trend.totals().expenses());assertEquals("1139.90",trend.totals().netSavings());
        assertEquals(new BigDecimal(trend.totals().expenses()),trend.months().stream().map(m->new BigDecimal(m.totals().expenses())).reduce(BigDecimal.ZERO,BigDecimal::add));
        assertEquals("0.00",trend.months().get(2).totals().income());assertNull(trend.months().get(2).totals().savingsRate());
        var partial=service.trend(new ReportQuery(LocalDate.of(2026,11,15),LocalDate.of(2026,12,1),null));
        assertEquals(LocalDate.of(2026,11,15),partial.months().getFirst().period().from());assertEquals(LocalDate.of(2026,12,1),partial.months().getLast().period().to());
    }
    @Test void comparisonsUseCalendarMonthsOrAdjacentEqualDayRanges(){
        var comparison=service.comparison(november);assertEquals("PREVIOUS_CALENDAR_MONTHS",comparison.comparisonMode());
        assertEquals(LocalDate.of(2026,10,1),comparison.previous().period().from());assertEquals(LocalDate.of(2026,10,31),comparison.previous().period().to());
        assertEquals("149.90",comparison.changes().get("netSavings").absoluteChange());assertEquals("14.99",comparison.changes().get("netSavings").percentageChange());
        assertEquals("-24.99",comparison.changes().get("income").percentageChange());assertNull(comparison.changes().get("refunds").percentageChange());assertEquals("26.64",comparison.savingsRate().percentagePointChange());
        var custom=service.comparison(new ReportQuery(LocalDate.of(2026,11,15),LocalDate.of(2026,11,30),null));
        assertEquals("PREVIOUS_EQUAL_LENGTH_PERIOD",custom.comparisonMode());assertEquals(LocalDate.of(2026,10,30),custom.previous().period().from());assertEquals(LocalDate.of(2026,11,14),custom.previous().period().to());assertEquals(16,custom.previous().period().calendarDays());
        var leap=service.comparison(new ReportQuery(LocalDate.of(2024,2,1),LocalDate.of(2024,2,29),null));assertEquals(31,leap.previous().period().calendarDays());assertEquals(29,leap.current().period().calendarDays());
    }
    @Test void pendingCountsAreAnOverlappingUnionAndNotFinancialCashFlow(){
        var review=service.review(november);assertEquals(6,review.pendingCount());assertEquals("1843.31",review.pendingAmount());
        assertEquals(2,review.needsReviewCount());assertEquals("700.30",review.needsReviewAmount());assertEquals(5,review.uncategorisedCount());assertEquals("1643.21",review.uncategorisedAmount());
        assertEquals(new BigDecimal(review.pendingAmount()),review.types().stream().map(t->new BigDecimal(t.amount())).reduce(BigDecimal.ZERO,BigDecimal::add));
        assertTrue(review.types().stream().filter(t->Set.of("UNKNOWN","TRANSFER","REVERSAL").contains(t.type())).noneMatch(TypeBucket::includedInCoreTotals));
    }
    @Test void defaultsUseKolkataMonthAtUtcBoundaryAndExposeEndExclusive(){
        var defaultReport=service.overview(new ReportQuery(null,null,null));assertEquals(LocalDate.of(2026,4,1),defaultReport.period().from());assertEquals(LocalDate.of(2026,4,30),defaultReport.period().to());
        assertEquals("Asia/Kolkata",defaultReport.period().timeZone());assertEquals(ZoneOffset.ofHoursMinutes(5,30),defaultReport.period().startInclusive().getOffset());assertEquals(LocalDate.of(2026,5,1),defaultReport.period().endExclusive().toLocalDate());
        assertEquals("0.00",defaultReport.totals().income());assertNull(defaultReport.totals().savingsRate());assertNull(defaultReport.coverage().firstTransactionDate());
        jdbc.update("update users set timezone='UTC' where id=?",owner.getId());when(provider.getCurrentUser()).thenReturn(users.findById(owner.getId()).orElseThrow());
        assertEquals(LocalDate.of(2026,3,1),service.overview(new ReportQuery(null,null,null)).period().from());
    }
    @Test void foreignCurrencyReportsRemainSeparateAndArchivedCategoriesRemainInHistoricalTotals(){
        var usd=service.overview(new ReportQuery(november.from(),november.to(),"usd"));assertEquals("USD",usd.currency());assertEquals("9999.99",usd.totals().expenses());assertEquals(1,usd.totals().transactionCount());assertNull(usd.totals().savingsRate());
        jdbc.update("update categories set is_archived=true where id=?",grocery.getId());
        var breakdown=service.expenses(november);assertEquals("350.40",breakdown.totalAmount());assertTrue(breakdown.categories().stream().filter(c->grocery.getId().equals(c.categoryId())).findFirst().orElseThrow().archived());
    }
    @Test void confirmedImportCoverageUsesTransactionDatesNotUploadOrCreatedDates(){
        var upload=imports.upload(new MockMultipartFile("file","report.csv","text/csv","Date,Description,Amount\n2026-11-11,Unknown synthetic report,-11.11\n".getBytes()));
        var mapped=imports.map(upload.importId(),new CsvMappingRequest("Date","Description",null,null,"Amount",null,null,"yyyy-MM-dd","Imported account"));
        imports.confirm(mapped.importId(),new ConfirmImportRequest("report",mapped.previewVersion(),true,true,Map.of()));
        var result=service.overview(november);assertEquals("361.51",result.totals().expenses());assertEquals(1,result.coverage().csvTransactions());assertEquals(1,result.coverage().observedImportBatches());assertTrue(result.coverage().observedAccounts().contains("Imported account"));
    }
    @Test void sqlAggregatesKeepLargeTotalsExactAndOrphanRefundsOutsideCoreSavings(){
        row(owner,"2026-09-01","9999999999999999.99",TransactionType.INCOME,salary,"Employer",false,"Savings");
        row(owner,"2026-09-02","9999999999999999.99",TransactionType.INCOME,salary,"Employer",false,"Savings");
        row(owner,"2026-09-03","0.03",TransactionType.EXPENSE,grocery,"Market",false,"Savings");
        var large=service.overview(new ReportQuery(LocalDate.of(2026,9,1),LocalDate.of(2026,9,30),null));
        assertEquals("19999999999999999.98",large.totals().income());assertEquals("19999999999999999.95",large.totals().netSavings());
        row(owner,"2026-08-01","25.00",TransactionType.REFUND,grocery,"Market",false,"Savings");
        row(owner,"2026-08-02","25.00",TransactionType.REVERSAL,grocery,"Market",false,"Savings");
        var orphan=service.overview(new ReportQuery(LocalDate.of(2026,8,1),LocalDate.of(2026,8,31),null));
        assertEquals("0.00",orphan.totals().netSavings());assertEquals("0.00",orphan.totals().income());assertEquals("-25.00",orphan.totals().netExpensesAfterRefunds());assertNull(orphan.totals().savingsRate());
    }
    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="REPORT_TEST_DATABASE_URL",matches=".*postgresql.*")
    void postgresReportsUseOneSnapshotWhenLedgerChangesBetweenAggregateQueries(){
        doAnswer(invocation->{
            ReportingRepository.Aggregate initial=(ReportingRepository.Aggregate)invocation.callRealMethod();
            var worker=java.util.concurrent.Executors.newSingleThreadExecutor();
            try {worker.submit(()->jdbc.update("INSERT INTO transactions (id,user_id,transaction_date,amount,type,description_original) VALUES (?,?,?,?,?,?)",
                UUID.randomUUID(),owner.getId(),LocalDate.of(2026,11,16),new BigDecimal("1.23"),"EXPENSE","Concurrent synthetic report row")).get(10,java.util.concurrent.TimeUnit.SECONDS);}
            finally {worker.shutdownNow();}
            return initial;
        }).when(reportingRepository).aggregate(owner.getId(),november.from(),november.to(),"INR");
        var result=service.expenses(november);
        assertEquals("350.40",result.totalAmount());
        assertEquals(new BigDecimal("350.40"),result.categories().stream().map(b->new BigDecimal(b.amount())).reduce(BigDecimal.ZERO,BigDecimal::add));
        assertEquals(new BigDecimal("351.63"),jdbc.queryForObject("select sum(amount) from transactions where user_id=? and currency='INR' and type='EXPENSE' and transaction_date between ? and ?",BigDecimal.class,owner.getId(),november.from(),november.to()));
    }
    @Test void invalidConfiguredZoneFallsBackExplicitlyAndMissingMerchantsReconcile(){
        jdbc.update("update users set timezone='invalid-zone' where id=?",owner.getId());when(provider.getCurrentUser()).thenReturn(users.findById(owner.getId()).orElseThrow());
        var result=service.overview(november);assertEquals("Asia/Kolkata",result.period().timeZone());assertTrue(result.coverage().warnings().stream().anyMatch(w->w.contains("timezone was invalid")));
        var merchants=service.merchants(november,100);assertTrue(merchants.merchants().stream().anyMatch(m->m.merchantKey()==null&&m.amount().equals("50.25")));assertEquals("0.00",merchants.remainderAmount());
    }
    @Test void httpEndpointsReturnDecimalStringsAndRejectInvalidQueries() throws Exception {
        for(String path:List.of("overview","income-breakdown","expense-breakdown","monthly-trend","top-merchants","top-expenses","uncategorised","period-comparison"))
            mvc.perform(get("/api/v1/reports/"+path).param("from","2026-11-01").param("to","2026-11-30")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/overview").param("from","2026-11-01").param("to","2026-11-30")).andExpect(jsonPath("$.totals.income").value("1500.30")).andExpect(jsonPath("$.totals.income").isString());
        for(String[] p:new String[][]{{"from","bad-date"},{"from","2026-11-01"},{"currency","INR;DROP"}})mvc.perform(get("/api/v1/reports/overview").param(p[0],p[1])).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/reports/overview").param("from","2026-12-01").param("to","2026-11-01")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/reports/overview").param("from","2000-01-01").param("to","2026-11-01")).andExpect(status().isBadRequest());
        for(String limit:List.of("0","101","bad"))mvc.perform(get("/api/v1/reports/top-merchants").param("limit",limit)).andExpect(status().isBadRequest());
    }
}
