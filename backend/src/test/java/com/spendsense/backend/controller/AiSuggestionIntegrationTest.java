package com.spendsense.backend.controller;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.CurrentUserProvider;
import java.math.BigDecimal;
import java.time.LocalDate;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:ai;MODE=PostgreSQL;DB_CLOSE_DELAY=-1","spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=","spring.jpa.database-platform=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false","app.ai.mode=mock"})
@AutoConfigureMockMvc
class AiSuggestionIntegrationTest {
    @Autowired MockMvc mvc;@Autowired UserAccountRepository users;@Autowired CategoryRepository categories;@Autowired TransactionRepository transactions;
    @MockitoBean CurrentUserProvider current;
    UserAccount owner;Category category;TransactionRecord row;
    @BeforeEach void fixture(){owner=users.saveAndFlush(new UserAccount());when(current.getCurrentUser()).thenReturn(owner);category=categories.saveAndFlush(new Category(owner,"Food & Dining",CategoryType.EXPENSE));row=new TransactionRecord(owner,LocalDate.of(2026,11,1),new BigDecimal("50.00"),TransactionType.EXPENSE,"Private synthetic reference 123456");row.setMerchantNormalised("Synthetic Cafe");row=transactions.saveAndFlush(row);}
    @Test void mockSuggestionIsReadOnlyAndAcceptsOnlyExplicitCorrection() throws Exception{
        mvc.perform(post("/api/v1/transactions/"+row.getId()+"/ai-suggestion")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUGGESTED")).andExpect(jsonPath("$.suggestion.categoryId").value(category.getId().toString()));
        assertNull(transactions.findById(row.getId()).orElseThrow().getCategory());
        mvc.perform(post("/api/v1/transactions/"+row.getId()+"/category").contentType("application/json").content("{\"categoryId\":\""+category.getId()+"\",\"merchant\":\"Synthetic Cafe\",\"saveRule\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.manualLocked").value(true));
        mvc.perform(post("/api/v1/transactions/"+row.getId()+"/ai-suggestion")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROTECTED"));
    }
    @Test void anotherOwnersRowIsNotFound() throws Exception{when(current.getCurrentUser()).thenReturn(users.saveAndFlush(new UserAccount()));mvc.perform(post("/api/v1/transactions/"+row.getId()+"/ai-suggestion")).andExpect(status().isNotFound());}
    @Test void unknownMerchantReturnsNoSuggestion() throws Exception{row.setMerchantNormalised("Unfamiliar Store");transactions.saveAndFlush(row);mvc.perform(post("/api/v1/transactions/"+row.getId()+"/ai-suggestion")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NO_SUGGESTION"));}
}
