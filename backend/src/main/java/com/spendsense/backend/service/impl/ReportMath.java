package com.spendsense.backend.service.impl;

import java.math.*;
import org.springframework.stereotype.Component;
import com.spendsense.backend.repository.ReportingRepository.Aggregate;
import com.spendsense.backend.dto.response.ReportingResponse.*;

@Component
public class ReportMath {
    public String money(BigDecimal value){return value.setScale(2,RoundingMode.UNNECESSARY).toPlainString();}
    public String percent(BigDecimal numerator,BigDecimal denominator){return denominator.signum()==0?null:numerator.multiply(new BigDecimal("100")).divide(denominator.abs(),2,RoundingMode.HALF_UP).toPlainString();}
    public Totals totals(Aggregate row){
        BigDecimal income=row.amount("income"),expense=row.amount("expense"),refund=row.amount("refund"),savings=income.subtract(expense);
        return new Totals(money(income),money(expense),money(refund),money(expense.subtract(refund)),money(savings),income.signum()>0?percent(savings,income):null,money(savings),money(row.amount("transfer")),money(row.amount("reversal")),money(row.amount("unknown")),
            row.count("transactions"),row.count("income"),row.count("expense"),row.count("refund"),row.count("transfer"),row.count("reversal"),row.count("unknown"),row.count("needs_review"),row.count("uncategorised"));
    }
    public Change change(String current,String previous){BigDecimal c=new BigDecimal(current),p=new BigDecimal(previous);return new Change(current,previous,money(c.subtract(p)),percent(c.subtract(p),p));}
}
