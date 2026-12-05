package com.spendsense.backend.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.repository.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:listing;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class TransactionListingIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccountRepository users;
    @Autowired CategoryRepository categories;
    @Autowired TransactionRepository transactions;
    Category category;

    @BeforeEach
    void seed() {
        UUID ownerId = UUID.randomUUID();
        jdbc.update("insert into users (id,email,timezone,default_currency,created_at,updated_at) values (?,?,?,?,current_timestamp,current_timestamp)",
                ownerId, "local@spendsense.invalid", "Asia/Kolkata", "INR");
        UserAccount owner = users.findById(ownerId).orElseThrow();
        category = categories.saveAndFlush(new Category(null, "Food", CategoryType.EXPENSE));
        save(owner, category, "2026-11-01", "10.00", "Coffee 100%", "Cafe", TransactionType.EXPENSE, true);
        save(owner, category, "2026-11-01", "20.00", "Lunch", "Cafe", TransactionType.EXPENSE, false);
        save(owner, null, "2026-11-02", "30.00", "Salary", null, TransactionType.INCOME, false);
        save(users.saveAndFlush(new UserAccount()), category, "2026-11-01", "40.00", "Private", "Cafe", TransactionType.EXPENSE, true);
    }

    private void save(UserAccount owner, Category category, String date, String amount, String description,
            String merchant, TransactionType type, boolean review) {
        var row = new TransactionRecord(owner, category, LocalDate.parse(date), new BigDecimal(amount), type, description);
        row.setMerchantNormalised(merchant);
        row.setNeedsReview(review);
        transactions.saveAndFlush(row);
    }

    @Test
    void combinesFiltersAndScopesRowsAndTotalsToOwner() throws Exception {
        mvc.perform(get("/api/v1/transactions").param("from", "2026-11-01").param("to", "2026-11-01")
                .param("type", "EXPENSE").param("categoryId", category.getId().toString())
                .param("merchant", "cAfE").param("source", "MANUAL").param("needsReview", "true"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].description").value("Coffee 100%"));
    }

    @Test
    void paginatesWithStableOrderAndOwnerScopedTotals() throws Exception {
        String first = mvc.perform(get("/api/v1/transactions").param("size", "1").param("page", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.page").value(1))
            .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(3))
            .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertEquals(first, mvc.perform(get("/api/v1/transactions")
                .param("size", "1").param("page", "1")).andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/v1/transactions").param("page", "99"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    void searchesLiteralWildcardsAndHandlesEmptyMatches() throws Exception {
        mvc.perform(get("/api/v1/transactions").param("search", "%"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/transactions").param("search", "cAFE").param("sort", "amount,asc"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[0].amount").value(10));
        mvc.perform(get("/api/v1/transactions").param("source", "CSV_IMPORT"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void rejectsInvalidFiltersAndPagination() throws Exception {
        for (String[] parameter : new String[][] {{"page","-1"}, {"size","0"}, {"size","101"},
                {"sort","owner,desc"}, {"type","INVALID"}, {"from","bad-date"}, {"categoryId","bad-id"}}) {
            mvc.perform(get("/api/v1/transactions").param(parameter[0], parameter[1]))
                .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/v1/transactions").param("from", "2026-12-01").param("to", "2026-11-01"))
            .andExpect(status().isBadRequest());
    }
}
