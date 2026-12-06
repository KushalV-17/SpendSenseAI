package com.spendsense.backend.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.mock.web.MockMultipartFile;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.service.impl.CsvImportServiceImpl;

@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:csv-sessions;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
    "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect","spring.jpa.hibernate.ddl-auto=create-drop","spring.flyway.enabled=false"})
class CsvImportSessionTest {
    static class MutableClock extends Clock {
        Instant now=Instant.parse("2026-12-06T00:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;} public Clock withZone(ZoneId zone){return this;} public Instant instant(){return now;}
    }
    @TestConfiguration static class Config { @Bean @Primary MutableClock testClock(){return new MutableClock();} }
    @Autowired MutableClock clock;
    @Autowired CsvImportServiceImpl service;
    @Autowired UserAccountRepository users;
    @Autowired ImportStagingRowRepository staging;
    @Autowired ImportBatchRepository batches;
    @MockitoBean CurrentUserProvider provider;
    @BeforeEach void owner(){when(provider.getCurrentUser()).thenReturn(users.saveAndFlush(new UserAccount()));}
    @Test void expiresPersistedPreviewsAndPurgesRawRows() {
        var now=clock.now;
        var preview=service.upload(new MockMultipartFile("file","a.csv","text/csv","a,b\n1,2".getBytes()));
        assertEquals(now.plus(Duration.ofMinutes(30)),preview.expiresAt());
        assertFalse(staging.findAllByBatch_IdOrderByRowNumberAsc(preview.importId()).isEmpty());
        clock.now=now.plus(Duration.ofMinutes(31));
        service.cleanup();
        assertThrows(ResourceNotFoundException.class,()->service.preview(preview.importId()));
        assertTrue(staging.findAllByBatch_IdOrderByRowNumberAsc(preview.importId()).isEmpty());
        assertEquals("EXPIRED",batches.findById(preview.importId()).orElseThrow().getStatus());
    }
    @Test void persistsRawRowsForResumeAndKeepsCancellationHistory() {
        var preview=service.upload(new MockMultipartFile("file","a.csv","text/csv","a,b\n1,2".getBytes()));
        assertEquals(preview.headers(),service.preview(preview.importId()).headers());
        service.cancel(preview.importId());
        assertEquals("CANCELLED",service.detail(preview.importId()).status());
        assertTrue(staging.findAllByBatch_IdOrderByRowNumberAsc(preview.importId()).isEmpty());
    }
}
