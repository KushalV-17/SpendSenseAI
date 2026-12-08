package com.spendsense.backend.service;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import com.spendsense.backend.fixtures.BankXlsFixture;
import com.spendsense.backend.service.impl.*;
import com.spendsense.backend.dto.request.CsvMappingRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.apache.poi.ss.util.CellRangeAddress;
class BankXlsLayoutTest{
 final CsvParser parser=new CsvParser();
 MockMultipartFile file(byte[] bytes){return new MockMultipartFile("file","report.xls","application/vnd.ms-excel",bytes);}
 @Test void extractsOnlyTransactionsAndPreservesContinuationAndWorksheetRows()throws Exception{
  var parsed=parser.parse(file(BankXlsFixture.bytes()));assertEquals(8,parsed.headers().size());assertEquals(2,parsed.rows().size());assertEquals(java.util.List.of(14,16),parsed.rowNumbers());assertEquals("Synthetic cafe\ncontinued synthetic narration",parsed.rows().getFirst().get(4));assertFalse(parsed.toString().contains("ACCOUNT METADATA"));assertFalse(parsed.toString().contains("Legends"));
  var rows=new CsvPreviewMapper().map(parsed,new CsvMappingRequest("Transaction Date","Transaction Remarks","Withdrawal Amount(INR)","Deposit Amount(INR)",null,"Balance(INR)",null,"dd/MM/yyyy","Synthetic account"));assertEquals(14,rows.getFirst().rowNumber());assertEquals(16,rows.getLast().rowNumber());assertEquals("125.25",rows.getFirst().amount().toPlainString());assertEquals("500.00",rows.getLast().amount().toPlainString());assertTrue(rows.stream().allMatch(r->r.status().equals("NEEDS_REVIEW")));
 }
 @Test void rejectsTransactionLikeRowsAfterLegend()throws Exception{var book=BankXlsFixture.workbook();var row=book.getSheetAt(0).createRow(18);row.createCell(1).setCellValue("3");row.createCell(3).setCellValue("03/11/2026");assertThrows(ResponseStatusException.class,()->parser.parse(file(XlsParserTest.bytes(book))));}
 @Test void rejectsMergedDataAndUnexpectedExtraColumns()throws Exception{
  var merged=BankXlsFixture.workbook();merged.getSheetAt(0).addMergedRegion(new CellRangeAddress(13,13,5,6));assertThrows(ResponseStatusException.class,()->parser.parse(file(XlsParserTest.bytes(merged))));
  var extra=BankXlsFixture.workbook();extra.getSheetAt(0).getRow(13).createCell(10).setCellValue("Unexpected data");assertThrows(ResponseStatusException.class,()->parser.parse(file(XlsParserTest.bytes(extra))));
 }
}
