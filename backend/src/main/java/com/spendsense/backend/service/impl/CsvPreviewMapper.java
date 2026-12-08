package com.spendsense.backend.service.impl;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import com.spendsense.backend.dto.request.CsvMappingRequest;
import com.spendsense.backend.dto.response.CsvPreviewResponse.Row;
import com.spendsense.backend.enums.TransactionType;

@Component
public class CsvPreviewMapper {
    private static final Map<String,String> DATES = Map.of("yyyy-MM-dd", "uuuu-MM-dd", "dd/MM/yyyy", "dd/MM/uuuu",
            "dd-MM-yyyy", "dd-MM-uuuu", "dd/MM/yy", "dd/MM/uu", "dd-MM-yy", "dd-MM-uu");
    private record Key(LocalDate date, BigDecimal amount, TransactionType type, String description) {}

    public List<Row> map(CsvParser.Parsed csv, CsvMappingRequest mapping) {
        validate(csv.headers(), mapping);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(DATES.get(mapping.dateFormat()), Locale.ROOT)
                .withResolverStyle(ResolverStyle.STRICT);
        Set<Key> seen = new HashSet<>();
        var rows = new ArrayList<Row>();
        for (int i = 0; i < csv.rows().size(); i++) {
            List<String> cells = csv.rows().get(i);
            LocalDate date = null; BigDecimal amount = null; BigDecimal balance = null;
            String description = cell(csv, cells, mapping.descriptionColumn());
            String reference = cell(csv, cells, mapping.referenceColumn());
            TransactionType type = null;
            var errors = new ArrayList<String>();
            try { date = LocalDate.parse(cell(csv, cells, mapping.dateColumn()), formatter); }
            catch (Exception e) { errors.add("Date does not match " + mapping.dateFormat()); }
            if (description.isBlank()) errors.add("Description is required");
            try {
                if (present(mapping.amountColumn())) {
                    BigDecimal signed = number(cell(csv, cells, mapping.amountColumn()));
                    type = signed.signum() < 0 ? TransactionType.EXPENSE : TransactionType.INCOME;
                    amount = signed.abs();
                } else {
                    BigDecimal debit = optionalNumber(cell(csv, cells, mapping.debitColumn()));
                    BigDecimal credit = optionalNumber(cell(csv, cells, mapping.creditColumn()));
                    if (debit.signum() < 0 || credit.signum() < 0 || (debit.signum() > 0 && credit.signum() > 0)) {
                        throw new IllegalArgumentException("Use a positive debit OR credit, not both");
                    }
                    amount = debit.signum() > 0 ? debit : credit;
                    type = debit.signum() > 0 ? TransactionType.EXPENSE : TransactionType.INCOME;
                }
                if (amount.signum() == 0) throw new IllegalArgumentException("Amount must be greater than zero");
            } catch (IllegalArgumentException e) { errors.add(e.getMessage()); }
            String balanceText = cell(csv, cells, mapping.balanceColumn());
            if (!balanceText.isBlank()) {
                try { balance = number(balanceText); }
                catch (IllegalArgumentException e) { errors.add("Balance: " + e.getMessage()); }
            }
            String status = "INVALID";
            if (errors.isEmpty()) {
                Key key = new Key(date, amount.stripTrailingZeros(), type, description.toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
                if (!seen.add(key)) {
                    status = "DUPLICATE_CANDIDATE";
                    errors.add("Matches an earlier row's date, amount, type and description in this file");
                } else if (present(mapping.amountColumn()) || BankXlsLayout.matchesHeaders(csv.headers())) {
                    status = "NEEDS_REVIEW";
                    errors.add(present(mapping.amountColumn())?"Type inferred from amount sign: negative expense, positive income. Confirm transfers/refunds later":"Type inferred from bank debit/credit columns. Review transfers, refunds and other credits before relying on spending or income totals");
                } else status = "VALID";
            }
            rows.add(new Row(csv.rowNumbers().get(i), date, description, amount, type, balance,
                    reference.isBlank() ? null : reference, status, List.copyOf(errors)));
        }
        return List.copyOf(rows);
    }

    private void validate(List<String> headers, CsvMappingRequest m) {
        if (!present(m.dateColumn()) || !present(m.descriptionColumn()) || (!present(m.dateFormat()) || !DATES.containsKey(m.dateFormat()))) {
            throw CsvParser.bad("Select date/description columns and a supported date format");
        }
        if (present(m.amountColumn()) == (present(m.debitColumn()) || present(m.creditColumn()))) {
            throw CsvParser.bad("Choose a signed amount column OR debit/credit columns");
        }
        Set<String> used = new HashSet<>();
        for (String column : new String[]{m.dateColumn(), m.descriptionColumn(), m.amountColumn(), m.debitColumn(), m.creditColumn(), m.balanceColumn(), m.referenceColumn()}) {
            if (present(column) && (!headers.contains(column) || !used.add(column))) throw CsvParser.bad("Each mapped column must exist and be used only once");
        }
    }

    static BigDecimal number(String raw) {
        String text = raw.trim().replaceFirst("(?i)^(?:INR|RS\\.?|₹)\\s*", "");
        boolean parentheses = text.startsWith("(") && text.endsWith(")");
        if (parentheses) text = "-" + text.substring(1, text.length() - 1).trim();
        if (!text.matches("[+-]?(?:\\d+|\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3})(?:\\.\\d{1,2})?")) {
            throw new IllegalArgumentException("Use decimal amounts with at most two places and valid Indian or Western grouping");
        }
        BigDecimal value = new BigDecimal(text.replace(",", ""));
        if (value.abs().compareTo(new BigDecimal("9999999999999999.99")) > 0) throw new IllegalArgumentException("Amount exceeds 16 whole digits");
        return value.setScale(2);
    }
    private BigDecimal optionalNumber(String text) { return text.isBlank() || text.equals("-") ? BigDecimal.ZERO : number(text); }
    private String cell(CsvParser.Parsed csv, List<String> cells, String column) {
        return present(column) ? cells.get(csv.headers().indexOf(column)).trim() : "";
    }
    private static boolean present(String text) { return text != null && !text.isBlank(); }
}
