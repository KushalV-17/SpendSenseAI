package com.spendsense.backend.service;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import com.spendsense.backend.service.impl.MerchantNormalizer;
class MerchantNormalizerTest {
    final MerchantNormalizer normalizer=new MerchantNormalizer();
    @Test void normalisesFakeUpiNarrationsWithoutUsingReferenceOrVpaAsMerchant() {
        for(String narration:new String[]{"UPI/DR/123456789012/SYNTH GROCER/synthgrocer@fakebank/pay", "upi/cr/FAKE12345/synthgrocer/fake@bank", "UPI/P2M/FAKE12345/Synthetic Grocer/ignored", "UPI/123456789012/SYNTH GROCER/fake@bank"}) {
            var result=normalizer.normalise(narration,null);
            assertEquals("Synthetic Grocer",result.display());assertEquals("synthetic grocer",result.key());
            assertEquals("Groceries",result.category());
        }
    }
    @Test void exactAliasesDoNotBecomeBroadSubstringRules() {
        assertNull(normalizer.normalise("UPI/DR/FAKE12345/SYNTH GROCER CASHBACK/fake@bank",null).category());
        assertNull(normalizer.normalise("Coffee at an unknown place",null).display());
        assertNull(normalizer.normalise("UPI/DR/FAKE12345/Unknown Seller/fake@bank",null).category());
        assertEquals("Unknown Seller",normalizer.normalise("UPI/DR/FAKE12345/Unknown Seller/fake@bank",null).display());
    }
    @Test void unicodeCaseExpansionDoesNotProduceAnOversizedPersistedKey() {
        String merchant="a".repeat(254)+"İ";
        var result=normalizer.normalise("UPI/DR/FAKE12345/"+merchant+"/fake@bank",null);
        assertEquals(merchant,result.display());assertNull(result.key());assertNull(result.category());
    }
    @Test void suppliedMerchantTakesPriorityAndUnicodeIsNormalisedSeparately() {
        assertEquals("Other Shop",normalizer.normalise("Synthetic Grocer"," Other   Shop ").display());
        assertEquals("synthetic grocer",normalizer.normalise("irrelevant","Ｓｙｎｔｈｅｔｉｃ　Ｇｒｏｃｅｒ").key());
    }
}
