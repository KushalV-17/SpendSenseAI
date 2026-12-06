package com.spendsense.backend.controller;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import com.spendsense.backend.service.CurrentUserProvider;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.repository.TransactionRepository;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:csv;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false"})
@AutoConfigureMockMvc
class CsvImportIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired TransactionRepository transactions;
    @Autowired com.spendsense.backend.repository.UserAccountRepository users;
    @MockitoBean CurrentUserProvider userProvider;
    @BeforeEach void user() { switchOwner(); }
    void switchOwner() {
        var user=users.saveAndFlush(new UserAccount());
        when(userProvider.getCurrentUser()).thenReturn(user);
    }
    String upload() throws Exception {
        var file=new MockMultipartFile("file","test.csv","text/csv","Date,Description,Amount\n2026-12-01,Test,-25.50\n2026-12-01,Test,-25.50\n".getBytes(StandardCharsets.UTF_8));
        String result=mvc.perform(multipart("/api/v1/imports").file(file)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("UPLOADED")).andReturn().getResponse().getContentAsString();
        return java.util.regex.Pattern.compile("\\\"importId\\\":\\\"([^\\\"]+)\\\"").matcher(result).results().findFirst().orElseThrow().group(1);
    }
    @Test void previewRemappingAndCancellationNeverWriteTransactions() throws Exception {
        long count=transactions.count(); String id=upload();
        mvc.perform(get("/api/v1/imports/{id}/preview",id)).andExpect(status().isOk());
        for(int i=0;i<2;i++) mvc.perform(post("/api/v1/imports/{id}/mapping",id).contentType("application/json").content("""
            {"dateColumn":"Date","descriptionColumn":"Description","amountColumn":"Amount","dateFormat":"yyyy-MM-dd","accountLabel":"Synthetic account"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.summary.possibleDuplicates").value(1))
            .andExpect(jsonPath("$.summary.needsReview").value(1));
        assertEquals(count,transactions.count());
        mvc.perform(delete("/api/v1/imports/{id}",id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/imports/{id}/preview",id)).andExpect(status().isNotFound());
        assertEquals(count,transactions.count());
    }
    @Test void confirmsThroughHttpAndListsOwnerScopedResultHistory() throws Exception {
        String id=upload();
        mvc.perform(post("/api/v1/imports/{id}/mapping",id).contentType("application/json").content("""
            {"dateColumn":"Date","descriptionColumn":"Description","amountColumn":"Amount","dateFormat":"yyyy-MM-dd","accountLabel":"HTTP savings"}
            """)).andExpect(status().isOk()).andExpect(jsonPath("$.previewVersion").value(1));
        String body="""
            {"idempotencyKey":"http-key","previewVersion":1,"acknowledgeReview":true,"acceptRejectedRows":true,"decisions":{"3":"SKIP"}}
            """;
        for(int i=0;i<2;i++)mvc.perform(post("/api/v1/imports/{id}/confirm",id).contentType("application/json").content(body))
            .andExpect(status().isOk()).andExpect(jsonPath("$.inserted").value(1)).andExpect(jsonPath("$.skipped").value(1));
        mvc.perform(get("/api/v1/imports")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/imports/{id}",id)).andExpect(status().isOk()).andExpect(jsonPath("$.result.inserted").value(1));
        switchOwner();
        mvc.perform(get("/api/v1/imports")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/imports/{id}",id)).andExpect(status().isNotFound());
    }
    @Test void scopesAllSessionEndpointsToOwner() throws Exception {
        String id=upload(); switchOwner();
        mvc.perform(get("/api/v1/imports/{id}/preview",id)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/imports/{id}",id)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/imports/{id}/mapping",id).contentType("application/json").content("""
            {"dateColumn":"Date","descriptionColumn":"Description","amountColumn":"Amount","dateFormat":"yyyy-MM-dd","accountLabel":"Synthetic account"}
            """)).andExpect(status().isNotFound());
    }
    @Test void boundsSessionsAndRejectsMissingOrMalformedUpload() throws Exception {
        for(int i=0;i<5;i++) upload();
        mvc.perform(multipart("/api/v1/imports").file(new MockMultipartFile("file","x.csv","text/csv","a,b\n1,2".getBytes())))
            .andExpect(status().isTooManyRequests());
        mvc.perform(multipart("/api/v1/imports")).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/v1/imports").file(new MockMultipartFile("file","x.csv","text/csv","a,b\n\"unterminated".getBytes())))
            .andExpect(status().isBadRequest());
    }
}
