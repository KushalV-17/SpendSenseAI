package com.spendsense.backend.service;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import com.spendsense.backend.service.impl.*;
import com.spendsense.backend.repository.*;
import com.spendsense.backend.entity.*;
import com.spendsense.backend.enums.*;
import tools.jackson.databind.json.JsonMapper;

class AiSuggestionTest {
    final UUID ownerId=UUID.randomUUID(),rowId=UUID.randomUUID(),catId=UUID.randomUUID();
    final AiSuggestionValidator validator=new AiSuggestionValidator();
    final List<AiCategoryProvider.AllowedCategory> allowed=List.of(new AiCategoryProvider.AllowedCategory(catId,"Food & Dining"));
    String response(String extra,String confidence){return "{\"categoryId\":\""+catId+"\",\"categoryName\":\"Food & Dining\",\"reason\":\"Synthetic example\",\"confidence\":"+confidence+extra+"}";}
    @Test void validatesStrictSchemaAndCategoryAllowList(){
        assertEquals("0.750",validator.validate(response("","0.75"),allowed).confidence());
        for(String raw:List.of("not JSON","[]",response(",\"amount\":12","0.75"),response("","1.1"),response("","\"0.5\""),response("","-0.1"),response("","0.5")+"{}",response(",\"reason\":\"duplicate\"","0.5"),response("","0.5").replace(catId.toString(),UUID.randomUUID().toString()),response("","0.5").replace("Food & Dining","Other")))assertThrows(Exception.class,()->validator.validate(raw,allowed));
    }
    @Test void sanitisesMerchantAndNeverUsesRawDescription(){
        assertEquals("synthetic cafe",AiSuggestionService.sanitise("Synthetic Cafe 999999 fake@bank 1234XYZ"));
        assertEquals("",AiSuggestionService.sanitise("555555 fake@bank"));
    }
    @Test void disabledAndManualProtectedNeverCallProvider() throws Exception{
        var fixture=new Fixture();when(fixture.provider.enabled()).thenReturn(false);
        assertEquals("DISABLED",fixture.service.suggest(rowId).status());verify(fixture.provider,never()).suggest(any());
        fixture.row.categorised(fixture.category,CategorisationSource.MANUAL,BigDecimal.ONE,false);
        assertEquals("PROTECTED",fixture.service.suggest(rowId).status());fixture.service.close();
    }
    @Test void suggestionDoesNotMutateLedgerAndInputContainsOnlySafeMerchantAndCategories() throws Exception{
        var fixture=new Fixture();when(fixture.provider.enabled()).thenReturn(true);when(fixture.provider.suggest(any())).thenReturn(response("","0.75"));
        var result=fixture.service.suggest(rowId);assertEquals("SUGGESTED",result.status());assertNull(fixture.row.getCategory());
        var input=org.mockito.ArgumentCaptor.forClass(AiCategoryProvider.Input.class);verify(fixture.provider).suggest(input.capture());
        assertEquals("synthetic cafe",input.getValue().merchant());assertEquals(allowed,input.getValue().categories());verify(fixture.transactions,never()).save(any());fixture.service.close();
    }
    @Test void invalidFailureAndTimeoutFallBackWithoutLeakingProviderErrors() throws Exception{
        var fixture=new Fixture();when(fixture.provider.enabled()).thenReturn(true);
        when(fixture.provider.suggest(any())).thenReturn("{\"secret\":\"private\"}");assertEquals("UNAVAILABLE",fixture.service.suggest(rowId).status());
        when(fixture.provider.suggest(any())).thenThrow(new IllegalStateException("provider key secret"));assertFalse(fixture.service.suggest(rowId).message().contains("secret"));
        doAnswer(inv->{Thread.sleep(1000);return response("","0.5");}).when(fixture.provider).suggest(any());
        long start=System.nanoTime();assertEquals("UNAVAILABLE",fixture.service.suggest(rowId).status());assertTrue(System.nanoTime()-start<900_000_000L);fixture.service.close();
    }
    @Test void anotherOwnersTransactionIsNotExposed(){
        var fixture=new Fixture();assertThrows(com.spendsense.backend.exception.ResourceNotFoundException.class,()->fixture.service.suggest(UUID.randomUUID()));fixture.service.close();
    }
    @Test void mockIsExplicitSyntheticOnly(){
        var provider=new LocalAiCategoryProvider("mock",JsonMapper.builder().build());assertTrue(provider.enabled());
        assertNotNull(provider.suggest(new AiCategoryProvider.Input("synthetic cafe",allowed)));
        assertNull(provider.suggest(new AiCategoryProvider.Input("unknown merchant",allowed)));
        assertFalse(new LocalAiCategoryProvider("disabled",JsonMapper.builder().build()).enabled());
        assertThrows(IllegalArgumentException.class,()->new LocalAiCategoryProvider("external",JsonMapper.builder().build()));
    }
    class Fixture {
        TransactionRepository transactions=mock(TransactionRepository.class);CategoryRepository categories=mock(CategoryRepository.class);
        CurrentUserProvider current=mock(CurrentUserProvider.class);AiCategoryProvider provider=mock(AiCategoryProvider.class);
        UserAccount owner=mock(UserAccount.class);Category category=mock(Category.class);TransactionRecord row;
        AiSuggestionService service;
        Fixture(){when(owner.getId()).thenReturn(ownerId);when(current.getCurrentUser()).thenReturn(owner);when(category.getId()).thenReturn(catId);when(category.getName()).thenReturn("Food & Dining");when(category.getType()).thenReturn(CategoryType.EXPENSE);
            row=new TransactionRecord(owner,LocalDate.of(2026,11,1),new BigDecimal("50.00"),TransactionType.EXPENSE,"RAW ACCOUNT PRIVATE REFERENCE 12345");row.setMerchantNormalised("Synthetic Cafe 99999 fake@bank");
            when(transactions.findByIdAndOwner_Id(rowId,ownerId)).thenReturn(Optional.of(row));when(categories.findAvailableForOwner(ownerId)).thenReturn(List.of(category));
            service=new AiSuggestionService(transactions,categories,current,provider,validator,50);
        }
    }
}
