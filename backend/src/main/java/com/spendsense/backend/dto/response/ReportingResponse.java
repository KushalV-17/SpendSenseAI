package com.spendsense.backend.dto.response;

import java.time.*;
import java.util.*;

public final class ReportingResponse {
    private ReportingResponse() {}
    public record Period(LocalDate from,LocalDate to,String timeZone,OffsetDateTime startInclusive,
        OffsetDateTime endExclusive,long calendarDays) {}
    public record Totals(String income,String expenses,String refunds,String netExpensesAfterRefunds,
        String netSavings,String savingsRate,String netCashFlow,String transfers,String reversals,
        String unknownAmount,long transactionCount,long incomeCount,long expenseCount,long refundCount,
        long transferCount,long reversalCount,long unknownCount,long needsReviewCount,long uncategorisedCount) {}
    public record Coverage(LocalDate firstTransactionDate,LocalDate lastTransactionDate,long observedTransactionDays,
        long calendarDays,long manualTransactions,long csvTransactions,List<String> observedAccounts,
        long observedAccountCount,boolean accountsTruncated,long unlabelledAccountTransactions,long observedImportBatches,Map<String,Long> otherCurrencies,
        boolean complete,List<String> warnings) {}
    public record Overview(String currency,Period period,Totals totals,Coverage coverage,String definition,String refundAdjustmentNotice) {}
    public record CategoryBucket(UUID categoryId,String categoryName,boolean archived,String amount,long count,String percentage) {}
    public record SourceBucket(String source,String amount,long count) {}
    public record Breakdown(String currency,Period period,String type,String totalAmount,long totalCount,
        List<CategoryBucket> categories,List<SourceBucket> sources) {}
    public record MerchantBucket(String merchantKey,String merchantName,String amount,long count) {}
    public record Merchants(String currency,Period period,int limit,String totalExpenses,long totalExpenseCount,
        List<MerchantBucket> merchants,String remainderAmount,long remainderCount) {}
    public record ExpenseItem(UUID id,LocalDate date,String description,String merchant,UUID categoryId,
        String categoryName,String amount,boolean needsReview) {}
    public record TopExpenses(String currency,Period period,int limit,String totalExpenses,long totalExpenseCount,
        List<ExpenseItem> transactions,String remainderAmount,long remainderCount) {}
    public record Month(String month,Period period,Totals totals) {}
    public record Trend(String currency,Period period,Totals totals,List<Month> months) {}
    public record Change(String current,String previous,String absoluteChange,String percentageChange) {}
    public record RateChange(String current,String previous,String percentagePointChange) {}
    public record Comparison(String currency,String comparisonMode,Overview current,Overview previous,
        Map<String,Change> changes,RateChange savingsRate,String percentageChangeDefinition) {}
    public record TypeBucket(String type,String amount,long count,boolean includedInCoreTotals) {}
    public record Review(String currency,Period period,long pendingCount,String pendingAmount,
        long needsReviewCount,String needsReviewAmount,long uncategorisedCount,String uncategorisedAmount,
        long unknownCount,List<TypeBucket> types,String definition) {}
}
