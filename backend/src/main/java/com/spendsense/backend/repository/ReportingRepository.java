package com.spendsense.backend.repository;

import java.math.BigDecimal;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.namedparam.*;
import org.springframework.stereotype.Repository;
import com.spendsense.backend.dto.response.ReportingResponse.*;

@Repository
public class ReportingRepository {
    public record Aggregate(Map<String,BigDecimal> amounts,Map<String,Long> counts,LocalDate first,LocalDate last) {
        public BigDecimal amount(String key){return amounts.getOrDefault(key,BigDecimal.ZERO);}
        public long count(String key){return counts.getOrDefault(key,0L);}
        public static Aggregate empty(){return new Aggregate(Map.of(),Map.of(),null,null);}
    }
    public record CategoryAmount(UUID id,String name,boolean archived,BigDecimal amount,long count) {}
    public record SourceAmount(String source,BigDecimal amount,long count) {}
    public record MerchantAmount(String key,String name,BigDecimal amount,long count) {}
    private static final Map<String,String> CONDITIONS;
    private static final Set<String> AMOUNTS=Set.of("income","expense","refund","transfer","reversal","unknown","needs_review","uncategorised","pending");
    private static final String RANGE=" t.user_id=:owner AND t.transaction_date BETWEEN :from AND :to AND t.currency=:currency ";
    private static final String STATS;
    static {
        Map<String,String> conditions=new LinkedHashMap<>();
        for(String type:List.of("income","expense","refund","transfer","reversal","unknown"))conditions.put(type,"t.type='"+type.toUpperCase(Locale.ROOT)+"'");
        conditions.put("needs_review","t.needs_review=true");conditions.put("uncategorised","t.category_id IS NULL");
        conditions.put("pending","(t.needs_review=true OR t.category_id IS NULL OR t.type='UNKNOWN')");
        conditions.put("manual","t.source='MANUAL'");conditions.put("csv","t.source='CSV_IMPORT'");
        conditions.put("unlabelled_account","(t.account_label IS NULL OR TRIM(t.account_label)='')");
        CONDITIONS=Collections.unmodifiableMap(conditions);
        StringBuilder sql=new StringBuilder("COUNT(*) AS transactions_count, MIN(t.transaction_date) AS first_date, MAX(t.transaction_date) AS last_date, COUNT(DISTINCT t.transaction_date) AS observed_days, COUNT(DISTINCT t.import_batch_id) AS observed_batches, COUNT(DISTINCT NULLIF(TRIM(t.account_label),'')) AS observed_accounts");
        conditions.forEach((name,condition)->{
            sql.append(", COALESCE(SUM(CASE WHEN ").append(condition).append(" THEN 1 ELSE 0 END),0) AS ").append(name).append("_count");
            if(AMOUNTS.contains(name))sql.append(", COALESCE(SUM(CASE WHEN ").append(condition).append(" THEN t.amount ELSE 0 END),0) AS ").append(name).append("_amount");
        });
        STATS=sql.toString();
    }
    private final NamedParameterJdbcTemplate jdbc;
    public ReportingRepository(NamedParameterJdbcTemplate jdbc){this.jdbc=jdbc;}
    private MapSqlParameterSource params(UUID owner,LocalDate from,LocalDate to,String currency){return new MapSqlParameterSource().addValue("owner",owner).addValue("from",from).addValue("to",to).addValue("currency",currency);}
    public Aggregate aggregate(UUID owner,LocalDate from,LocalDate to,String currency){
        return jdbc.queryForObject("SELECT "+STATS+" FROM transactions t WHERE "+RANGE,params(owner,from,to,currency),(rs,n)->read(rs));
    }
    private Aggregate read(ResultSet rs)throws SQLException{
        Map<String,BigDecimal> amounts=new HashMap<>();Map<String,Long> counts=new HashMap<>();
        for(String key:AMOUNTS)amounts.put(key,rs.getBigDecimal(key+"_amount"));
        for(String key:CONDITIONS.keySet())counts.put(key,rs.getLong(key+"_count"));
        counts.put("transactions",rs.getLong("transactions_count"));counts.put("observed_days",rs.getLong("observed_days"));counts.put("observed_batches",rs.getLong("observed_batches"));counts.put("observed_accounts",rs.getLong("observed_accounts"));
        return new Aggregate(Map.copyOf(amounts),Map.copyOf(counts),rs.getObject("first_date",LocalDate.class),rs.getObject("last_date",LocalDate.class));
    }
    public Map<YearMonth,Aggregate> monthly(UUID owner,LocalDate from,LocalDate to,String currency){
        Map<YearMonth,Aggregate> result=new HashMap<>();
        jdbc.query("SELECT EXTRACT(YEAR FROM t.transaction_date) AS report_year, EXTRACT(MONTH FROM t.transaction_date) AS report_month, "+STATS+" FROM transactions t WHERE "+RANGE+
            " GROUP BY EXTRACT(YEAR FROM t.transaction_date),EXTRACT(MONTH FROM t.transaction_date)",params(owner,from,to,currency),rs->{result.put(YearMonth.of(rs.getInt("report_year"),rs.getInt("report_month")),read(rs));});
        return result;
    }
    public List<CategoryAmount> categories(UUID owner,LocalDate from,LocalDate to,String currency,String type){
        return jdbc.query("SELECT t.category_id,c.name,c.is_archived,SUM(t.amount) AS total,COUNT(*) AS records FROM transactions t LEFT JOIN categories c ON c.id=t.category_id WHERE "+RANGE+
            " AND t.type=:type GROUP BY t.category_id,c.name,c.is_archived ORDER BY total DESC,t.category_id ASC NULLS LAST",params(owner,from,to,currency).addValue("type",type),
            (rs,n)->new CategoryAmount(rs.getObject("category_id",UUID.class),rs.getString("name"),rs.getBoolean("is_archived"),rs.getBigDecimal("total"),rs.getLong("records")));
    }
    public List<SourceAmount> sources(UUID owner,LocalDate from,LocalDate to,String currency,String type){
        return jdbc.query("SELECT t.source,SUM(t.amount) AS total,COUNT(*) AS records FROM transactions t WHERE "+RANGE+" AND t.type=:type GROUP BY t.source ORDER BY total DESC,t.source",
            params(owner,from,to,currency).addValue("type",type),(rs,n)->new SourceAmount(rs.getString("source"),rs.getBigDecimal("total"),rs.getLong("records")));
    }
    public List<MerchantAmount> merchants(UUID owner,LocalDate from,LocalDate to,String currency,int limit){
        return jdbc.query("SELECT NULLIF(LOWER(TRIM(t.merchant_normalised)),'') AS merchant_key,MIN(t.merchant_normalised) AS merchant_name,SUM(t.amount) AS total,COUNT(*) AS records FROM transactions t WHERE "+RANGE+
            " AND t.type='EXPENSE' GROUP BY NULLIF(LOWER(TRIM(t.merchant_normalised)),'') ORDER BY total DESC,merchant_key ASC NULLS LAST LIMIT :limit",params(owner,from,to,currency).addValue("limit",limit),
            (rs,n)->new MerchantAmount(rs.getString("merchant_key"),rs.getString("merchant_name"),rs.getBigDecimal("total"),rs.getLong("records")));
    }
    public List<ExpenseItem> topExpenses(UUID owner,LocalDate from,LocalDate to,String currency,int limit){
        return jdbc.query("SELECT t.id,t.transaction_date,t.description_original,t.merchant_normalised,t.category_id,c.name,t.amount,t.needs_review FROM transactions t LEFT JOIN categories c ON c.id=t.category_id WHERE "+RANGE+
            " AND t.type='EXPENSE' ORDER BY t.amount DESC,t.transaction_date DESC,t.id ASC LIMIT :limit",params(owner,from,to,currency).addValue("limit",limit),
            (rs,n)->new ExpenseItem(rs.getObject("id",UUID.class),rs.getObject("transaction_date",LocalDate.class),rs.getString("description_original"),rs.getString("merchant_normalised"),rs.getObject("category_id",UUID.class),rs.getString("name"),rs.getBigDecimal("amount").setScale(2).toPlainString(),rs.getBoolean("needs_review")));
    }
    public List<TypeBucket> pendingTypes(UUID owner,LocalDate from,LocalDate to,String currency){
        return jdbc.query("SELECT t.type,SUM(t.amount) AS total,COUNT(*) AS records FROM transactions t WHERE "+RANGE+" AND "+CONDITIONS.get("pending")+" GROUP BY t.type ORDER BY t.type",params(owner,from,to,currency),
            (rs,n)->new TypeBucket(rs.getString("type"),rs.getBigDecimal("total").setScale(2).toPlainString(),rs.getLong("records"),Set.of("INCOME","EXPENSE").contains(rs.getString("type"))));
    }
    public List<String> accounts(UUID owner,LocalDate from,LocalDate to,String currency){return jdbc.query("SELECT DISTINCT TRIM(t.account_label) AS label FROM transactions t WHERE "+RANGE+" AND t.account_label IS NOT NULL AND TRIM(t.account_label)<>'' ORDER BY label LIMIT 100",params(owner,from,to,currency),(rs,n)->rs.getString("label"));}
    public Map<String,Long> otherCurrencies(UUID owner,LocalDate from,LocalDate to,String currency){
        Map<String,Long> result=new TreeMap<>();jdbc.query("SELECT t.currency,COUNT(*) AS records FROM transactions t WHERE t.user_id=:owner AND t.transaction_date BETWEEN :from AND :to AND t.currency<>:currency GROUP BY t.currency",params(owner,from,to,currency),rs->{result.put(rs.getString("currency").trim(),rs.getLong("records"));});return result;
    }
}
