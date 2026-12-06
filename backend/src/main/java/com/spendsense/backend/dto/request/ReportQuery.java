package com.spendsense.backend.dto.request;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
public record ReportQuery(
    @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
    @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,String currency) {}
