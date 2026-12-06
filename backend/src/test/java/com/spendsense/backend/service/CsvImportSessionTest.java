package com.spendsense.backend.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.Clock;
import java.time.Instant;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.entity.UserAccount;
import com.spendsense.backend.exception.ResourceNotFoundException;
import com.spendsense.backend.service.impl.*;
class CsvImportSessionTest {
    @Test void expiresPreviewsAndFreesCapacityWithoutWritingToDatabase() {
        Clock clock=mock(Clock.class); Instant now=Instant.parse("2026-12-06T00:00:00Z");
        when(clock.instant()).thenReturn(now);
        CurrentUserProvider provider=mock(CurrentUserProvider.class);
        UserAccount owner=mock(UserAccount.class); when(owner.getId()).thenReturn(UUID.randomUUID());
        when(provider.getCurrentUser()).thenReturn(owner);
        var service=new CsvImportServiceImpl(provider,new CsvParser(),new CsvPreviewMapper(),clock);
        var file=new MockMultipartFile("file","a.csv","text/csv","a,b\n1,2".getBytes());
        var preview=service.upload(file);
        assertEquals(now.plus(Duration.ofMinutes(30)),preview.expiresAt());
        when(clock.instant()).thenReturn(now.plus(Duration.ofMinutes(30)));
        service.cleanup();
        assertThrows(ResourceNotFoundException.class,()->service.preview(preview.importId()));
        assertNotNull(service.upload(file));
    }
    @Test void capsTotalSessionsAcrossOwners() {
        Clock clock=Clock.systemUTC(); CurrentUserProvider provider=mock(CurrentUserProvider.class);
        var service=new CsvImportServiceImpl(provider,new CsvParser(),new CsvPreviewMapper(),clock);
        var file=new MockMultipartFile("file","a.csv","text/csv","a,b\n1,2".getBytes());
        for(int i=0;i<20;i++) {
            UserAccount owner=mock(UserAccount.class); when(owner.getId()).thenReturn(UUID.randomUUID());
            when(provider.getCurrentUser()).thenReturn(owner); service.upload(file);
        }
        assertEquals(429,assertThrows(ResponseStatusException.class,()->service.upload(file)).getStatusCode().value());
    }
}
