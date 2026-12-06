package com.spendsense.backend.service;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import com.spendsense.backend.repository.ReportingRepository.Aggregate;
import com.spendsense.backend.service.impl.ReportMath;
class ReportMathTest {
    final ReportMath math=new ReportMath();
    @Test void separatesRefundsAndExcludedTypesFromCoreSavings(){
        var input=new Aggregate(Map.of("income",new BigDecimal("80000.00"),"expense",new BigDecimal("42000.00"),"refund",new BigDecimal("1200.00"),"transfer",new BigDecimal("5000.00"),"reversal",new BigDecimal("100.00"),"unknown",new BigDecimal("999.00")),Map.of(),null,null);
        var result=math.totals(input);
        assertEquals("38000.00",result.netSavings());assertEquals("38000.00",result.netCashFlow());assertEquals("47.50",result.savingsRate());
        assertEquals("40800.00",result.netExpensesAfterRefunds());assertEquals("1200.00",result.refunds());
        assertEquals("5000.00",result.transfers());assertEquals("100.00",result.reversals());assertEquals("999.00",result.unknownAmount());
    }
    @Test void preservesDeficitsAndTreatsZeroIncomeAndOrphanRefundsSafely(){
        var zero=math.totals(new Aggregate(Map.of("expense",new BigDecimal("100.00"),"refund",new BigDecimal("200.00")),Map.of(),null,null));
        assertEquals("-100.00",zero.netSavings());assertNull(zero.savingsRate());assertEquals("-100.00",zero.netExpensesAfterRefunds());
        var deficit=math.totals(new Aggregate(Map.of("income",new BigDecimal("100.00"),"expense",new BigDecimal("150.00")),Map.of(),null,null));
        assertEquals("-50.00",deficit.netSavings());assertEquals("-50.00",deficit.savingsRate());
        var orphan=math.totals(new Aggregate(Map.of("refund",new BigDecimal("25.00"),"reversal",new BigDecimal("25.00")),Map.of(),null,null));
        assertEquals("0.00",orphan.netSavings());assertEquals("-25.00",orphan.netExpensesAfterRefunds());assertEquals("25.00",orphan.reversals());
    }
    @Test void usesExactLargeDecimalTotalsAndFinalPercentageRounding(){
        var total=math.totals(new Aggregate(Map.of("income",new BigDecimal("19999999999999999.98"),"expense",new BigDecimal("0.03")),Map.of(),null,null));
        assertEquals("19999999999999999.95",total.netSavings());
        assertEquals("33.33",math.percent(BigDecimal.ONE,new BigDecimal("3")));
        assertEquals("66.67",math.percent(new BigDecimal("2"),new BigDecimal("3")));
        assertEquals("50.00",math.change("-50.00","-100.00").percentageChange());
        assertNull(math.change("100.00","0.00").percentageChange());
    }
}
