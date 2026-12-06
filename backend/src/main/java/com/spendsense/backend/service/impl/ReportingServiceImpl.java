package com.spendsense.backend.service.impl;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.YearMonth;
import java.time.DateTimeException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.dto.request.ReportQuery;
import com.spendsense.backend.dto.response.ReportingResponse.*;
import com.spendsense.backend.repository.ReportingRepository;
import com.spendsense.backend.repository.ReportingRepository.Aggregate;
import com.spendsense.backend.service.*;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class ReportingServiceImpl implements ReportingService {
    private static final ZoneId DEFAULT_ZONE=ZoneId.of("Asia/Kolkata");
    private static final String DEFINITION="Net savings and net cash flow are recorded INCOME minus gross EXPENSE. REFUND, TRANSFER, REVERSAL and UNKNOWN are excluded from these core totals. Typed review-required rows remain included.";
    private static final String REFUNDS="Expenses minus refunds is an unlinked, informational figure only. Original purchases/refunds are not linked, may lie outside this range, and may produce a negative figure. It is not used to calculate net savings, cash flow or savings rate.";
    private record Context(UUID owner,String currency,ZoneId zone,LocalDate from,LocalDate to,boolean zoneFallback) {}
    private final ReportingRepository repository;
    private final CurrentUserProvider current;
    private final Clock clock;
    private final ReportMath math;
    public ReportingServiceImpl(ReportingRepository repository,CurrentUserProvider current,Clock clock,ReportMath math){this.repository=repository;this.current=current;this.clock=clock;this.math=math;}

    public Overview overview(ReportQuery query){return overview(context(query));}
    private Overview overview(Context c){Aggregate data=aggregate(c);return new Overview(c.currency(),period(c,c.from(),c.to()),math.totals(data),coverage(c,data),DEFINITION,REFUNDS);}
    public Breakdown income(ReportQuery query){return breakdown(context(query),"INCOME");}
    public Breakdown expenses(ReportQuery query){return breakdown(context(query),"EXPENSE");}
    private Breakdown breakdown(Context c,String type){
        Aggregate data=aggregate(c);String key=type.toLowerCase(Locale.ROOT);BigDecimal total=data.amount(key);
        var categories=repository.categories(c.owner(),c.from(),c.to(),c.currency(),type).stream()
            .map(r->new CategoryBucket(r.id(),r.id()==null?"Uncategorised":r.name(),r.archived(),math.money(r.amount()),r.count(),math.percent(r.amount(),total))).toList();
        var sources=repository.sources(c.owner(),c.from(),c.to(),c.currency(),type).stream().map(r->new SourceBucket(r.source(),math.money(r.amount()),r.count())).toList();
        return new Breakdown(c.currency(),period(c,c.from(),c.to()),type,math.money(total),data.count(key),categories,sources);
    }
    public Merchants merchants(ReportQuery query,int limit){
        limit(limit);Context c=context(query);Aggregate data=aggregate(c);
        var rows=repository.merchants(c.owner(),c.from(),c.to(),c.currency(),limit);
        BigDecimal shown=rows.stream().map(ReportingRepository.MerchantAmount::amount).reduce(BigDecimal.ZERO,BigDecimal::add);
        long shownCount=rows.stream().mapToLong(ReportingRepository.MerchantAmount::count).sum();
        return new Merchants(c.currency(),period(c,c.from(),c.to()),limit,math.money(data.amount("expense")),data.count("expense"),rows.stream()
            .map(r->new MerchantBucket(r.key(),r.key()==null?"Unknown merchant":r.name().trim(),math.money(r.amount()),r.count())).toList(),math.money(data.amount("expense").subtract(shown)),data.count("expense")-shownCount);
    }
    public TopExpenses topExpenses(ReportQuery query,int limit){
        limit(limit);Context c=context(query);Aggregate data=aggregate(c);
        var rows=repository.topExpenses(c.owner(),c.from(),c.to(),c.currency(),limit);
        BigDecimal shown=rows.stream().map(r->new BigDecimal(r.amount())).reduce(BigDecimal.ZERO,BigDecimal::add);
        return new TopExpenses(c.currency(),period(c,c.from(),c.to()),limit,math.money(data.amount("expense")),data.count("expense"),rows,math.money(data.amount("expense").subtract(shown)),data.count("expense")-rows.size());
    }
    public Trend trend(ReportQuery query){
        Context c=context(query);var grouped=repository.monthly(c.owner(),c.from(),c.to(),c.currency());
        var months=new ArrayList<Month>();
        for(YearMonth month=YearMonth.from(c.from());!month.isAfter(YearMonth.from(c.to()));month=month.plusMonths(1)){
            LocalDate from=month.atDay(1).isBefore(c.from())?c.from():month.atDay(1);
            LocalDate to=month.atEndOfMonth().isAfter(c.to())?c.to():month.atEndOfMonth();
            months.add(new Month(month.toString(),period(c,from,to),math.totals(grouped.getOrDefault(month,Aggregate.empty()))));
        }
        return new Trend(c.currency(),period(c,c.from(),c.to()),math.totals(aggregate(c)),List.copyOf(months));
    }
    public Review review(ReportQuery query){
        Context c=context(query);Aggregate data=aggregate(c);
        return new Review(c.currency(),period(c,c.from(),c.to()),data.count("pending"),math.money(data.amount("pending")),data.count("needs_review"),math.money(data.amount("needs_review")),
            data.count("uncategorised"),math.money(data.amount("uncategorised")),data.count("unknown"),repository.pendingTypes(c.owner(),c.from(),c.to(),c.currency()),
            "Pending is the union of needs-review, uncategorised and UNKNOWN rows. These counts overlap; do not add them. Amounts are positive face-value magnitudes across all types, not net cash flow.");
    }
    public Comparison comparison(ReportQuery query){
        Context c=context(query);LocalDate previousTo=c.from().minusDays(1),previousFrom;String mode;
        if(c.from().getDayOfMonth()==1&&c.to().equals(YearMonth.from(c.to()).atEndOfMonth())){
            long months=ChronoUnit.MONTHS.between(YearMonth.from(c.from()),YearMonth.from(c.to()))+1;
            previousFrom=c.from().minusMonths(months);mode="PREVIOUS_CALENDAR_MONTHS";
        }else{previousFrom=c.from().minusDays(ChronoUnit.DAYS.between(c.from(),c.to())+1);mode="PREVIOUS_EQUAL_LENGTH_PERIOD";}
        Overview now=overview(c),before=overview(new Context(c.owner(),c.currency(),c.zone(),previousFrom,previousTo,c.zoneFallback()));
        Totals a=now.totals(),b=before.totals();Map<String,Change> changes=new LinkedHashMap<>();
        changes.put("income",math.change(a.income(),b.income()));changes.put("expenses",math.change(a.expenses(),b.expenses()));changes.put("refunds",math.change(a.refunds(),b.refunds()));
        changes.put("netExpensesAfterRefunds",math.change(a.netExpensesAfterRefunds(),b.netExpensesAfterRefunds()));changes.put("netSavings",math.change(a.netSavings(),b.netSavings()));
        String points=a.savingsRate()==null||b.savingsRate()==null?null:math.money(new BigDecimal(a.savingsRate()).subtract(new BigDecimal(b.savingsRate())));
        return new Comparison(c.currency(),mode,now,before,Collections.unmodifiableMap(changes),new RateChange(a.savingsRate(),b.savingsRate(),points),
            "Percentage change = (current - previous) / abs(previous) * 100; null when previous is zero. Savings-rate change uses published percentage points, not percent growth.");
    }
    private Aggregate aggregate(Context c){return repository.aggregate(c.owner(),c.from(),c.to(),c.currency());}
    private Coverage coverage(Context c,Aggregate data){
        var other=repository.otherCurrencies(c.owner(),c.from(),c.to(),c.currency());var warnings=new ArrayList<String>();
        warnings.add("Observed transactions do not prove complete account or statement coverage; this is a recorded ledger report, not a verified bank balance.");
        if(data.count("pending")>0)warnings.add("Pending classification exists. Typed income/expense rows remain counted; UNKNOWN rows are excluded from core totals.");
        if(data.amount("refund").signum()>0)warnings.add(REFUNDS);
        if(data.amount("reversal").signum()>0)warnings.add("REVERSAL rows are separately reported and never offset income/expenses without original-transaction linkage.");
        if(!other.isEmpty())warnings.add("Transactions in other currencies are excluded. No FX conversion is performed.");
        if(data.count("transactions")==0)warnings.add("No transactions in the selected currency/date range.");
        if(c.zoneFallback())warnings.add("Configured timezone was invalid; Asia/Kolkata is used.");
        return new Coverage(data.first(),data.last(),data.count("observed_days"),ChronoUnit.DAYS.between(c.from(),c.to())+1,data.count("manual"),data.count("csv"),
            repository.accounts(c.owner(),c.from(),c.to(),c.currency()),data.count("observed_accounts"),data.count("observed_accounts")>100,data.count("unlabelled_account"),data.count("observed_batches"),other,false,List.copyOf(warnings));
    }
    private Context context(ReportQuery query){
        if(query==null)query=new ReportQuery(null,null,null);
        var owner=current.getCurrentUser();ZoneId zone;boolean fallback=false;
        try{zone=ZoneId.of(owner.getTimezone());}catch(DateTimeException|NullPointerException e){zone=DEFAULT_ZONE;fallback=true;}
        LocalDate from=query.from(),to=query.to();
        if((from==null)!=(to==null))throw bad("Provide both from and to, or omit both for the current calendar month");
        if(from==null){YearMonth month=YearMonth.from(LocalDate.now(clock.withZone(zone)));from=month.atDay(1);to=month.atEndOfMonth();}
        if(from.getYear()<1900||to.getYear()>9998||from.isAfter(to)||ChronoUnit.DAYS.between(from,to)>=3660)throw bad("Use an ordered date range from year 1900 through 9998 with at most 3660 inclusive days");
        String currency=query.currency()==null?"INR":query.currency().trim().toUpperCase(Locale.ROOT);
        if(!currency.matches("[A-Z]{3}"))throw bad("Currency must be a three-letter ledger code");
        return new Context(owner.getId(),currency,zone,from,to,fallback);
    }
    private Period period(Context c,LocalDate from,LocalDate to){return new Period(from,to,c.zone().getId(),from.atStartOfDay(c.zone()).toOffsetDateTime(),to.plusDays(1).atStartOfDay(c.zone()).toOffsetDateTime(),ChronoUnit.DAYS.between(from,to)+1);}
    private void limit(int value){if(value<1||value>100)throw bad("Limit must be between 1 and 100");}
    private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
