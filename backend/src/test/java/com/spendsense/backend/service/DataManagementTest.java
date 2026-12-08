package com.spendsense.backend.service;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.spendsense.backend.service.impl.DataManagementService;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.dto.request.ResetDataRequest;
import java.time.Clock;
class DataManagementTest{
 @Test void resetIsDisabledWithoutExplicitServerOptIn(){var service=new DataManagementService(mock(TransactionRepository.class),mock(UserAccountRepository.class),mock(CurrentUserProvider.class),mock(org.springframework.jdbc.core.JdbcTemplate.class),false,Clock.systemUTC());var error=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.reset(new ResetDataRequest(true,"DELETE MY LOCAL DATA")));assertEquals(403,error.getStatusCode().value());}
 @Test void oversizedExportFailsExplicitlyBeforeLoadingRows(){
  var repo=mock(TransactionRepository.class);var user=mock(com.spendsense.backend.entity.UserAccount.class);var current=mock(CurrentUserProvider.class);when(current.getCurrentUser()).thenReturn(user);when(user.getId()).thenReturn(java.util.UUID.randomUUID());
  when(repo.count(org.mockito.ArgumentMatchers.<org.springframework.data.jpa.domain.Specification<com.spendsense.backend.entity.TransactionRecord>>any())).thenReturn(25001L);
  var service=new DataManagementService(repo,mock(UserAccountRepository.class),current,mock(org.springframework.jdbc.core.JdbcTemplate.class),false,Clock.systemUTC());
  var error=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->service.export(null,null));assertEquals(413,error.getStatusCode().value());
 }
}
