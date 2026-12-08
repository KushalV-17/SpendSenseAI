package com.spendsense.backend.service.impl;

import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.hssf.usermodel.HSSFSheet;

/** Explicit report-table profile; personal metadata above the detected headers is not staged. */
final class BankXlsLayout {
    private static final List<String> KEYS=List.of("sno","valuedate","transactiondate","chequenumber","transactionremarks","withdrawalamountinr","depositamountinr","balanceinr");
    static boolean matchesHeaders(List<String> headers){return headers.stream().map(s->s.toLowerCase(Locale.ROOT).replaceAll("[\\s.()]", "")).toList().equals(KEYS);}
    private final XlsParser values;
    BankXlsLayout(XlsParser values){this.values=values;}
    CsvParser.Parsed parse(HSSFSheet sheet){
        int header=-1,start=-1;
        for(int r=0;r<=Math.min(sheet.getLastRowNum(),49)&&header<0;r++){
            Row row=sheet.getRow(r);if(row==null)continue;
            for(int col=0;col<=42;col++)if(matches(row,col)){header=r;start=col;break;}
        }
        if(header<0)return null;
        if(sheet.getPhysicalNumberOfRows()>6000)throw CsvParser.bad("XLS report exceeds 6000 physical rows");
        for(Cell cell:sheet.getRow(header))if((cell.getColumnIndex()<start||cell.getColumnIndex()>=start+8)&&!values.value(cell).isBlank())throw CsvParser.bad("Unexpected headers outside the detected XLS table");
        var headers=new ArrayList<String>();for(int i=0;i<8;i++)headers.add(values.value(sheet.getRow(header).getCell(start+i)).trim());
        var rows=new ArrayList<List<String>>();var numbers=new ArrayList<Integer>();var serials=new HashSet<String>();
        boolean footer=false;
        for(int r=header+1;r<=sheet.getLastRowNum();r++){
            Row row=sheet.getRow(r);if(row==null)continue;
            var cells=new ArrayList<String>();for(int c=0;c<8;c++)cells.add(values.value(row.getCell(start+c)));
            for(Cell c:row)if((c.getColumnIndex()<start||c.getColumnIndex()>=start+8)&&!values.value(c).isBlank())throw CsvParser.bad("Unexpected XLS data outside the detected statement table");
            if(cells.stream().allMatch(String::isBlank))continue;
            if(!footer&&matches(row,start))continue;
            boolean merged=fullWidthMerge(sheet,r,start);
            if(!footer&&cells.getFirst().trim().matches("(?i)legends?(?:\\s|:).*")&&only(cells,0)&&merged){footer=true;continue;}
            if(footer){if(!only(cells,0)||!merged)throw CsvParser.bad("Unexpected transaction-like data after the XLS legend");continue;}
            if(intersectsMerge(sheet,r,start))throw CsvParser.bad("Merged cells inside the XLS transaction table are not supported");
            if(cells.getFirst().trim().matches("[1-9][0-9]*")){
                if(!serials.add(cells.getFirst().trim()))throw CsvParser.bad("Duplicate serial number in XLS statement");
                if(rows.size()>=CsvParser.MAX_ROWS)throw CsvParser.bad("XLS exceeds 2000 transactions");
                rows.add(cells);numbers.add(r+1);
            }else if(only(cells,4)&&!rows.isEmpty()){
                var previous=rows.getLast();previous.set(4,values.text(previous.get(4)+"\n"+cells.get(4)));
            }else throw CsvParser.bad("Unrecognized row inside XLS statement at worksheet row "+(r+1));
        }
        if(rows.isEmpty())throw CsvParser.bad("XLS statement contains no transaction rows");
        return new CsvParser.Parsed(headers,rows,numbers);
    }
    private boolean matches(Row row,int start){
        for(int c=0;c<8;c++){Cell cell=row.getCell(start+c);if(cell==null||cell.getCellType()!=CellType.STRING||!cell.getStringCellValue().toLowerCase(Locale.ROOT).replaceAll("[\\s.()]","").equals(KEYS.get(c)))return false;}
        return true;
    }
    private boolean only(List<String> cells,int allowed){for(int c=0;c<cells.size();c++)if(c!=allowed&&!cells.get(c).isBlank())return false;return !cells.get(allowed).isBlank();}
    private boolean fullWidthMerge(Sheet sheet,int row,int start){for(var area:sheet.getMergedRegions())if(area.getFirstRow()==row&&area.getLastRow()==row&&area.getFirstColumn()==start&&area.getLastColumn()==start+7)return true;return false;}
    private boolean intersectsMerge(Sheet sheet,int row,int start){for(var area:sheet.getMergedRegions())if(area.getFirstRow()<=row&&area.getLastRow()>=row&&area.getFirstColumn()<start+8&&area.getLastColumn()>=start)return true;return false;}
}
