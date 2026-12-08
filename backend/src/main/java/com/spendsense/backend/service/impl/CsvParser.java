package com.spendsense.backend.service.impl;

import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CsvParser {
    public static final int MAX_BYTES = 1024 * 1024;
    public static final int MAX_ROWS = 2000;
    private static final Set<String> MIME_TYPES = Set.of("text/csv", "application/csv", "text/plain",
            "application/vnd.ms-excel", "application/octet-stream");
    public record Parsed(List<String> headers,List<List<String>> rows,List<Integer> rowNumbers) {
        public Parsed(List<String> headers,List<List<String>> rows){this(headers,rows,java.util.stream.IntStream.range(0,rows.size()).mapToObj(i->i+2).toList());}
        public Parsed{if(rowNumbers.size()!=rows.size())throw new IllegalArgumentException("Row number count mismatch");headers=List.copyOf(headers);rows=rows.stream().map(List::copyOf).toList();rowNumbers=List.copyOf(rowNumbers);}
    }

    public Parsed parse(MultipartFile file) {
        String name = file.getOriginalFilename();
        String mime = file.getContentType();
        boolean xls=name!=null&&name.toLowerCase(Locale.ROOT).endsWith(".xls");
        if (xls) {
            if(mime!=null&&!Set.of("application/vnd.ms-excel","application/octet-stream","application/x-excel").contains(mime.toLowerCase(Locale.ROOT).split(";",2)[0].trim()))throw bad("Choose a binary .xls workbook");
            if(file.isEmpty())throw bad("Statement file is empty");
            if(file.getSize()>MAX_BYTES)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Statement exceeds 1 MiB");
            try(var input=file.getInputStream()) {
                byte[] bytes=input.readNBytes(MAX_BYTES+1);
                if(bytes.length>MAX_BYTES)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Statement exceeds 1 MiB");
                return new XlsParser().parse(bytes);
            }catch(ResponseStatusException e){throw e;}catch(java.io.IOException e){throw bad("Unable to read XLS statement");}
        }
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".csv")
                || (mime != null && !MIME_TYPES.contains(mime.toLowerCase(Locale.ROOT).split(";", 2)[0].trim()))) {
            throw bad("Choose a .csv or .xls statement");
        }
        if (file.isEmpty()) throw bad("CSV file is empty");
        if (file.getSize() > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "CSV exceeds 1 MiB");
        try {
            byte[] bytes;
            try (var input = file.getInputStream()) { bytes = input.readNBytes(MAX_BYTES + 1); }
            if (bytes.length > MAX_BYTES) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
            String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            if (text.chars().anyMatch(c -> (c < 32 && c != '\r' && c != '\n' && c != '\t') || c == 127)) {
                throw bad("CSV contains unsupported control characters");
            }
            var rows = new ArrayList<List<String>>();
            List<String> headers = null;
            try (var parser = CSVFormat.RFC4180.builder().setIgnoreEmptyLines(true).get().parse(new StringReader(text))) {
                for (CSVRecord record : parser) {
                    if (record.size() > 50) throw bad("CSV exceeds 50 columns");
                    List<String> cells = record.toList();
                    if (cells.stream().anyMatch(cell -> cell.length() > 4096)) throw bad("CSV cell exceeds 4096 characters");
                    if (headers == null) {
                        headers = cells.stream().map(String::trim).toList();
                        if (headers.size() < 2 || headers.stream().anyMatch(String::isBlank)
                                || new HashSet<>(headers).size() != headers.size()) throw bad("CSV headers must be unique and non-empty (at least two columns)");
                    } else {
                        if (rows.size() >= MAX_ROWS) throw bad("CSV exceeds 2000 data rows");
                        if (cells.size() != headers.size()) throw bad("CSV row " + record.getRecordNumber() + " has a different column count");
                        rows.add(List.copyOf(cells));
                    }
                }
            }
            if (headers == null || rows.isEmpty()) throw bad("CSV needs a header and at least one data row");
            return new Parsed(headers, List.copyOf(rows));
        } catch (ResponseStatusException e) { throw e; }
        catch (Exception e) { throw bad("Unable to parse CSV. Use valid UTF-8, comma delimiters and correctly quoted fields"); }
    }

    static ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
