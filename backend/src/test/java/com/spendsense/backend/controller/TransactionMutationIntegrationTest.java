package com.spendsense.backend.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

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
import jakarta.persistence.EntityManager;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:mutations;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
    "spring.datasource.password=", "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"
})
@AutoConfigureMockMvc
@Transactional
class TransactionMutationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserAccountRepository users;
    @Autowired CategoryRepository categories;
    @Autowired TransactionRepository transactions;
    @Autowired EntityManager em;
    UserAccount owner;
    TransactionRecord transaction;
    static final String BODY = """
        {"transactionDate":"2026-11-03","amount":123.45,"type":"REFUND","description":" Refund ",
         "merchant":" Store ","notes":"Updated"}
        """;

    @BeforeEach
    void seed() {
        UUID ownerId = UUID.randomUUID();
        jdbc.update("insert into users (id,email,timezone,default_currency,created_at,updated_at) values (?,?,?,?,current_timestamp,current_timestamp)",
                ownerId, "local@spendsense.invalid", "Asia/Kolkata", "INR");
        owner = users.findById(ownerId).orElseThrow();
        transaction = save(owner);
    }

    private TransactionRecord save(UserAccount user) {
        var row = new TransactionRecord(user, LocalDate.of(2026, 11, 1), new BigDecimal("10.00"), TransactionType.EXPENSE, "Original");
        row.setAccountLabel("Old account");
        return transactions.saveAndFlush(row);
    }

    @Test
    void updatesPersistedEditableFieldsAndPreservesIdentity() throws Exception {
        UUID id = transaction.getId();
        var created = transaction.getCreatedAt();
        mvc.perform(put("/api/v1/transactions/{id}", id).contentType("application/json").content(BODY))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id.toString()))
            .andExpect(jsonPath("$.amount").value(123.45)).andExpect(jsonPath("$.type").value("REFUND"))
            .andExpect(jsonPath("$.description").value(" Refund "))
            .andExpect(jsonPath("$.merchant").value("Store"))
            .andExpect(jsonPath("$.needsReview").value(true));
        em.clear();
        var updated = transactions.findById(id).orElseThrow();
        assertEquals(new BigDecimal("123.45"), updated.getAmount());
        assertEquals(LocalDate.of(2026, 11, 3), updated.getTransactionDate());
        assertEquals("Updated", updated.getNotes());
        assertNull(updated.getAccountLabel());
        assertEquals(owner.getId(), updated.getOwner().getId());
        assertEquals(created, updated.getCreatedAt());
        assertFalse(updated.getUpdatedAt().isBefore(created));
        assertEquals(TransactionSource.MANUAL, updated.getSource());
    }

    @Test
    void assignsAndClearsCategoryAndRecalculatesReviewState() throws Exception {
        var category = categories.saveAndFlush(new Category(null, "Food", CategoryType.EXPENSE));
        String categorised = BODY.replace("REFUND", "EXPENSE").replace("\"notes\":\"Updated\"", "\"categoryId\":\"" + category.getId() + "\"");
        mvc.perform(put("/api/v1/transactions/{id}", transaction.getId()).contentType("application/json").content(categorised))
            .andExpect(status().isOk()).andExpect(jsonPath("$.categoryId").value(category.getId().toString()))
            .andExpect(jsonPath("$.categorisationSource").value("MANUAL"))
            .andExpect(jsonPath("$.needsReview").value(false));
        mvc.perform(put("/api/v1/transactions/{id}", transaction.getId()).contentType("application/json").content(BODY))
            .andExpect(status().isOk()).andExpect(jsonPath("$.categoryId").doesNotExist())
            .andExpect(jsonPath("$.categorisationSource").value("UNRESOLVED"))
            .andExpect(jsonPath("$.needsReview").value(true));
    }

    @Test
    void rejectsInvalidInputAndCategoryWithoutChangingTransaction() throws Exception {
        for (String invalid : new String[] {BODY.replace("123.45", "0"), BODY.replace("123.45", "1.001"),
                BODY.replace("2026-11-03", "bad-date"), BODY.replace(" Refund ", " "), "{}", "{"}) {
            mvc.perform(put("/api/v1/transactions/{id}", transaction.getId()).contentType("application/json").content(invalid))
                .andExpect(status().isBadRequest());
        }
        var incomeCategory = categories.saveAndFlush(new Category(null, "Salary", CategoryType.INCOME));
        String invalidCategory = BODY.replace("REFUND", "EXPENSE").replace("\"notes\":\"Updated\"", "\"categoryId\":\"" + incomeCategory.getId() + "\"");
        mvc.perform(put("/api/v1/transactions/{id}", transaction.getId()).contentType("application/json").content(invalidCategory))
            .andExpect(status().isUnprocessableContent());
        em.clear();
        assertEquals("Original", transactions.findById(transaction.getId()).orElseThrow().getDescriptionOriginal());
    }

    @Test
    void rejectsMutationsForOtherOwnerAndMissingIds() throws Exception {
        var other = save(users.saveAndFlush(new UserAccount()));
        for (UUID id : new UUID[] {other.getId(), UUID.randomUUID()}) {
            mvc.perform(put("/api/v1/transactions/{id}", id).contentType("application/json").content(BODY))
                .andExpect(status().isNotFound());
            mvc.perform(delete("/api/v1/transactions/{id}", id)).andExpect(status().isNotFound());
        }
        em.clear();
        assertEquals("Original", transactions.findById(other.getId()).orElseThrow().getDescriptionOriginal());
    }

    @Test
    void deletesOwnedTransactionAndReturnsNoContent() throws Exception {
        UUID id = transaction.getId();
        mvc.perform(delete("/api/v1/transactions/{id}", id)).andExpect(status().isNoContent())
            .andExpect(content().string(""));
        em.flush(); em.clear();
        assertTrue(transactions.findById(id).isEmpty());
        mvc.perform(get("/api/v1/transactions/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/transactions/{id}", id)).andExpect(status().isNotFound());
    }
}
