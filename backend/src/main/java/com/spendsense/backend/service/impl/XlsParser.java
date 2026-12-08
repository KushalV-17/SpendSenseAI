package com.spendsense.backend.service.impl;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.util.*;
import org.apache.poi.hssf.usermodel.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.springframework.web.server.ResponseStatusException;

/** Reads values only. No macro execution, formula evaluation, external retrieval or temporary files. */
final class XlsParser {
    CsvParser.Parsed parse(byte[] bytes) {
        try(var input=new ByteArrayInputStream(bytes);var fs=new POIFSFileSystem(input)) {
            for(var entry:fs.getRoot()) {
                String name=entry.getName().toLowerCase(Locale.ROOT);
                if(name.contains("vba")||name.equals("macros"))throw CsvParser.bad("Remove macros before uploading an XLS statement");
            }
            try(var book=new HSSFWorkbook(fs)) {
                if(!book.getAllEmbeddedObjects().isEmpty())throw CsvParser.bad("Remove embedded objects before uploading an XLS statement");
                HSSFSheet selected=null;
                for(int i=0;i<book.getNumberOfSheets();i++) {
                    HSSFSheet sheet=book.getSheetAt(i);
                    if(!hasContent(sheet))continue;
                    if(book.isSheetHidden(i)||book.isSheetVeryHidden(i))throw CsvParser.bad("XLS statements cannot contain hidden data sheets");
                    if(selected!=null)throw CsvParser.bad("Upload an XLS workbook containing exactly one data sheet");
                    selected=sheet;
                }
                if(selected==null)throw CsvParser.bad("XLS needs a header and at least one data row");
                var bank=new BankXlsLayout(this).parse(selected);
                if(bank!=null)return bank;
                if(selected.getNumMergedRegions()>0)throw CsvParser.bad("Unmerge cells and put column headers in the first XLS row");
                Row header=selected.getRow(0);
                if(header==null||header.getLastCellNum()<2||header.getLastCellNum()>50)throw CsvParser.bad("XLS first row must contain 2–50 column headers");
                int width=header.getLastCellNum();var headers=new ArrayList<String>();
                for(int col=0;col<width;col++) {
                    Cell cell=header.getCell(col);
                    if(cell==null||cell.getCellType()!=CellType.STRING)throw CsvParser.bad("XLS column headers must be unique non-empty text");
                    headers.add(text(cell.getStringCellValue()).trim());
                }
                if(headers.stream().anyMatch(String::isBlank)||new HashSet<>(headers).size()!=headers.size())throw CsvParser.bad("XLS column headers must be unique non-empty text");
                int last=selected.getLastRowNum();while(last>0&&!hasContent(selected.getRow(last)))last--;
                if(last>CsvParser.MAX_ROWS)throw CsvParser.bad("XLS exceeds 2000 data rows");
                var rows=new ArrayList<List<String>>();
                for(int index=1;index<=last;index++) {
                    Row row=selected.getRow(index);
                    if(!hasContent(row))throw CsvParser.bad("Remove empty rows inside the XLS table (row "+(index+1)+")");
                    for(Cell cell:row)if(cell.getColumnIndex()>=width&&cell.getCellType()!=CellType.BLANK)throw CsvParser.bad("XLS row "+(index+1)+" contains cells beyond the headers");
                    var cells=new ArrayList<String>();for(int col=0;col<width;col++)cells.add(value(row.getCell(col)));
                    rows.add(List.copyOf(cells));
                }
                if(rows.isEmpty())throw CsvParser.bad("XLS needs a header and at least one data row");
                return new CsvParser.Parsed(List.copyOf(headers),List.copyOf(rows));
            }
        }catch(ResponseStatusException e){throw e;}
        catch(Exception e){throw CsvParser.bad("Unable to read XLS. Use an unencrypted Excel 97–2003 workbook with a single plain table, or export CSV");}
    }
    private boolean hasContent(Sheet sheet){for(Row row:sheet)if(hasContent(row))return true;return false;}
    private boolean hasContent(Row row){if(row==null)return false;for(Cell cell:row)if(cell.getCellType()!=CellType.BLANK&&(cell.getCellType()!=CellType.STRING||!cell.getStringCellValue().isBlank()))return true;return false;}
    String value(Cell cell){
        if(cell==null||cell.getCellType()==CellType.BLANK)return "";
        return switch(cell.getCellType()){
            case BLANK -> "";
            case STRING -> text(cell.getStringCellValue());
            case NUMERIC -> {
                double raw=cell.getNumericCellValue();
                if(!Double.isFinite(raw))throw CsvParser.bad("XLS contains an invalid numeric value");
                if(DateUtil.isCellDateFormatted(cell)){
                    if(!DateUtil.isValidExcelDate(raw)||(!((HSSFWorkbook)cell.getSheet().getWorkbook()).getInternalWorkbook().isUsing1904DateWindowing()&&raw>=60&&raw<61))throw CsvParser.bad("XLS contains an invalid date");
                    var date=cell.getLocalDateTimeCellValue();
                    if(date==null||date.getYear()<1900||date.getYear()>9998)throw CsvParser.bad("XLS date is outside supported years");
                    yield date.toLocalDate().toString();
                }
                // Decode the stored Excel number once into decimal text, never calculate money in double.
                BigDecimal decimal=BigDecimal.valueOf(raw).stripTrailingZeros();
                if(decimal.precision()>15||decimal.abs().compareTo(new BigDecimal("10000000000000"))>=0)throw CsvParser.bad("Store large amounts and long reference IDs as text in XLS to preserve precision");
                yield decimal.toPlainString();
            }
            case FORMULA -> throw CsvParser.bad("XLS formula cells are not supported; export values only");
            case BOOLEAN, ERROR, _NONE -> throw CsvParser.bad("XLS contains an unsupported cell value; use text, dates or numbers");
        };
    }
    String text(String value){
        if(value.length()>4096)throw CsvParser.bad("XLS cell exceeds 4096 characters");
        if(value.chars().anyMatch(c->(c<32&&c!='\r'&&c!='\n'&&c!='\t')||c==127))throw CsvParser.bad("XLS contains unsupported control characters");
        return value;
    }
}
