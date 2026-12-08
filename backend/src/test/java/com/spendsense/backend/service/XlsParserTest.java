package com.spendsense.backend.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.time.LocalDateTime;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.service.impl.CsvParser;
import com.spendsense.backend.service.impl.CsvPreviewMapper;
import com.spendsense.backend.dto.request.CsvMappingRequest;

class XlsParserTest {
 final CsvParser parser=new CsvParser();
 static HSSFWorkbook workbook(){var book=new HSSFWorkbook();var sheet=book.createSheet("Statement");var header=sheet.createRow(0);for(int i=0;i<3;i++)header.createCell(i).setCellValue(new String[]{"Date","Description","Amount"}[i]);var row=sheet.createRow(1);row.createCell(0).setCellValue("2026-11-02");row.createCell(1).setCellValue("Synthetic cafe");row.createCell(2).setCellValue(-125.25);return book;}
 public static byte[] bytes(HSSFWorkbook book)throws Exception{try(book;var out=new ByteArrayOutputStream()){book.write(out);return out.toByteArray();}}
 MockMultipartFile file(byte[] bytes){return new MockMultipartFile("file","synthetic.xls","application/vnd.ms-excel",bytes);}
 @Test void readsTypedNumbersDatesAndTextWithoutMoneyRounding()throws Exception{
  var book=workbook();var cell=book.getSheetAt(0).getRow(1).getCell(0);cell.setCellValue(LocalDateTime.of(2026,11,2,0,0));var style=book.createCellStyle();style.setDataFormat(book.createDataFormat().getFormat("dd/MM/yyyy"));cell.setCellStyle(style);
  var parsed=parser.parse(file(bytes(book)));assertEquals("2026-11-02",parsed.rows().getFirst().getFirst());assertEquals("-125.25",parsed.rows().getFirst().get(2));
  var rows=new CsvPreviewMapper().map(parsed,new CsvMappingRequest("Date","Description",null,null,"Amount",null,null,"yyyy-MM-dd","Synthetic account"));assertEquals("125.25",rows.getFirst().amount().toPlainString());assertEquals("EXPENSE",rows.getFirst().type().name());
 }
 @Test void preservesTextMoneyAndReferenceLeadingZeros()throws Exception{var b=workbook();b.getSheetAt(0).getRow(1).getCell(1).setCellValue("000012345678901234");b.getSheetAt(0).getRow(1).getCell(2).setCellValue("9999999999999999.99");var row=parser.parse(file(bytes(b))).rows().getFirst();assertEquals("000012345678901234",row.get(1));assertEquals("9999999999999999.99",row.get(2));}
 @Test void rejectsFormulasErrorsAndPrecisionUnsafeNumbers()throws Exception{
  var formula=workbook();formula.getSheetAt(0).getRow(1).getCell(2).setCellFormula("1+2");assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(formula))));
  var error=workbook();error.getSheetAt(0).getRow(1).getCell(2).setCellErrorValue((byte)7);assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(error))));
  var large=workbook();large.getSheetAt(0).getRow(1).getCell(2).setCellValue(10000000000000d);assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(large))));
  var precise=workbook();precise.getSheetAt(0).getRow(1).getCell(2).setCellValue(1.234567890123456);assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(precise))));
 }
 @Test void rejectsAmbiguousHeadersSheetsAndRowGaps()throws Exception{
  var multiple=workbook();multiple.createSheet("Other").createRow(0).createCell(0).setCellValue("Other data");assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(multiple))));
  var hidden=workbook();hidden.setSheetHidden(0,true);assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(hidden))));
  var duplicate=workbook();duplicate.getSheetAt(0).getRow(0).getCell(1).setCellValue("Date");assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(duplicate))));
  var gaps=workbook();gaps.getSheetAt(0).createRow(3).createCell(0).setCellValue("2026-11-03");assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(gaps))));
  var merged=workbook();merged.getSheetAt(0).addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0,0,0,1));assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(merged))));
 }
 @Test void enforcesBoundsAndRejectsDisguisedFiles()throws Exception{
  assertThrows(ResponseStatusException.class,()->parser.parse(file("a,b\n1,2".getBytes())));
  assertThrows(ResponseStatusException.class,()->parser.parse(file(new byte[]{'P','K',3,4})));
  assertEquals(413,assertThrows(ResponseStatusException.class,()->parser.parse(file(new byte[CsvParser.MAX_BYTES+1]))).getStatusCode().value());
  var rows=workbook();rows.getSheetAt(0).createRow(2001).createCell(0).setCellValue("Too many");assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(rows))));
  var longCell=workbook();longCell.getSheetAt(0).getRow(1).getCell(1).setCellValue("x".repeat(4097));assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(longCell))));
  var columns=workbook();columns.getSheetAt(0).getRow(1).createCell(50).setCellValue("Extra");assertThrows(ResponseStatusException.class,()->parser.parse(file(bytes(columns))));
 }
 @Test void rejectsProtectedWorkbookWithoutExposingPassword()throws Exception{
  byte[] encrypted;org.apache.poi.hssf.record.crypto.Biff8EncryptionKey.setCurrentUserPassword("synthetic-only-password");try{encrypted=bytes(workbook());}finally{org.apache.poi.hssf.record.crypto.Biff8EncryptionKey.setCurrentUserPassword(null);}
  var error=assertThrows(ResponseStatusException.class,()->parser.parse(file(encrypted)));assertFalse(error.getReason().contains("synthetic-only-password"));
 }
}
