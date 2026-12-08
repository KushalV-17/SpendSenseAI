package com.spendsense.backend.fixtures;
import java.io.*;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.util.CellRangeAddress;

/** Entirely fabricated bank-report layout, with no personal account or transaction data. */
public final class BankXlsFixture {
 public static HSSFWorkbook workbook(){
  var book=new HSSFWorkbook();var sheet=book.createSheet("Synthetic report");
  sheet.createRow(1).createCell(1).setCellValue("SYNTHETIC ACCOUNT METADATA - DO NOT IMPORT");sheet.addMergedRegion(new CellRangeAddress(1,1,1,8));
  var header=sheet.createRow(12);String[] names={"S No.","Value Date","Transaction Date","Cheque Number","Transaction Remarks","Withdrawal Amount(INR)","Deposit Amount(INR)","Balance(INR)"};
  for(int c=0;c<8;c++)header.createCell(c+1).setCellValue(names[c]);
  String[][] data={{"1","01/11/2026","01/11/2026","","Synthetic cafe","125.25","0.00","874.75"},{"2","02/11/2026","02/11/2026","","Synthetic credit for review","0.00","500.00","1374.75"}};
  for(int i=0;i<2;i++){var row=sheet.createRow(i==0?13:15);for(int c=0;c<8;c++)row.createCell(c+1).setCellValue(data[i][c]);}
  sheet.createRow(14).createCell(5).setCellValue("continued synthetic narration");
  sheet.createRow(16).createCell(1).setCellValue("Legends used in synthetic statement");sheet.addMergedRegion(new CellRangeAddress(16,16,1,8));
  sheet.createRow(17).createCell(1).setCellValue("SYN = fabricated fixture description");sheet.addMergedRegion(new CellRangeAddress(17,17,1,8));return book;
 }
 public static byte[] bytes()throws Exception{try(var book=workbook();var out=new ByteArrayOutputStream()){book.write(out);return out.toByteArray();}}
 public static void main(String[] args)throws Exception{java.nio.file.Files.write(java.nio.file.Path.of(args[0]),bytes());}
}
