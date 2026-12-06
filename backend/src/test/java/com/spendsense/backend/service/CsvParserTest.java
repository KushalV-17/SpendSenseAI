package com.spendsense.backend.service;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.spendsense.backend.service.impl.CsvParser;
import com.spendsense.backend.service.impl.CsvPreviewMapper;
import com.spendsense.backend.dto.request.CsvMappingRequest;

class CsvParserTest {
    final CsvParser parser = new CsvParser();
    final CsvPreviewMapper mapper = new CsvPreviewMapper();
    MockMultipartFile csv(String text) { return new MockMultipartFile("file","test.csv","text/csv",text.getBytes(StandardCharsets.UTF_8)); }
    CsvMappingRequest mapping(String amount, String debit, String credit, String format) {
        return new CsvMappingRequest("Date","Description",debit,credit,amount,null,null,format,"Synthetic account");
    }
    @Test
    void parsesBomQuotedCommasAndMultilineCells() {
        var data=parser.parse(csv("\uFEFFDate,Description,Amount\r\n2026-12-01,\"A, B\nC\",\"1,23,456.78\"\r\n"));
        assertEquals("A, B\nC",data.rows().getFirst().get(1));
        var rows=mapper.map(data,mapping("Amount",null,null,"yyyy-MM-dd"));
        assertEquals("123456.78",rows.getFirst().amount().toPlainString());
        assertEquals("NEEDS_REVIEW",rows.getFirst().status());
    }
    @Test
    void classifiesSyntheticFixtureWithoutSavingAnything() throws Exception {
        byte[] bytes=getClass().getResourceAsStream("/fixtures/synthetic-bank.csv").readAllBytes();
        var data=parser.parse(new MockMultipartFile("file","synthetic.csv","text/csv",bytes));
        var rows=mapper.map(data,new CsvMappingRequest("Date","Narration","Withdrawal","Deposit",null,"Balance","Reference","dd/MM/yyyy","Synthetic account"));
        assertEquals(6,rows.size());
        assertEquals("VALID",rows.get(0).status());
        assertEquals("DUPLICATE_CANDIDATE",rows.get(2).status());
        assertEquals("INVALID",rows.get(3).status());
        assertEquals("INVALID",rows.get(4).status());
        assertEquals("VALID",rows.get(5).status());
        assertEquals("Synthetic multiline\nmerchant note",rows.get(5).description());
    }
    @Test
    void supportsSignedAccountingAmountsAndStrictDates() {
        var data=parser.parse(csv("Date,Description,Amount\n01-12-26,Test,INR (10.50)\n31-02-26,Invalid,12\n"));
        var rows=mapper.map(data,mapping("Amount",null,null,"dd-MM-yy"));
        assertEquals("10.50",rows.get(0).amount().toPlainString());
        assertEquals("EXPENSE",rows.get(0).type().name());
        assertEquals(2026,rows.get(0).date().getYear());
        assertEquals("INVALID",rows.get(1).status());
    }
    @Test
    void rejectsMalformedAndUnsupportedFiles() {
        for(String text:new String[]{"", "Date,Description\n", "Date,Date\n1,2", "Date,\n1,2", "Date,Description\n1", "Date,Description\n1,\"unfinished", "Date,Description\n1,\u0000"}) {
            assertThrows(ResponseStatusException.class,()->parser.parse(csv(text)));
        }
        assertThrows(ResponseStatusException.class,()->parser.parse(new MockMultipartFile("file","test.csv","text/csv",new byte[]{(byte)0xc3,0x28})));
        assertThrows(ResponseStatusException.class,()->parser.parse(new MockMultipartFile("file","test.exe","text/csv","a,b\n1,2".getBytes())));
        assertThrows(ResponseStatusException.class,()->parser.parse(new MockMultipartFile("file","test.csv","image/png","a,b\n1,2".getBytes())));
    }
    @Test
    void enforcesSizeRowsColumnsAndCellLimits() {
        assertEquals(413,assertThrows(ResponseStatusException.class,()->parser.parse(new MockMultipartFile("file","large.csv","text/csv",new byte[CsvParser.MAX_BYTES+1]))).getStatusCode().value());
        assertThrows(ResponseStatusException.class,()->parser.parse(csv("a,b\n"+"1,2\n".repeat(2001))));
        assertThrows(ResponseStatusException.class,()->parser.parse(csv("a,b\n1,"+"x".repeat(4097))));
        String headers=java.util.stream.IntStream.range(0,51).mapToObj(i->"c"+i).collect(java.util.stream.Collectors.joining(","));
        assertThrows(ResponseStatusException.class,()->parser.parse(csv(headers+"\n"+"1,".repeat(50)+"1")));
    }
    @Test
    void rejectsInvalidMappingsAndMalformedMoneyAtRowLevel() {
        var data=parser.parse(csv("Date,Description,Amount\n2026-12-01,Test,\"12,34\"\n2026-12-02,Test,1.234\n2026-12-03,Test,0\n"));
        var rows=mapper.map(data,mapping("Amount",null,null,"yyyy-MM-dd"));
        assertTrue(rows.stream().allMatch(r->r.status().equals("INVALID")));
        assertThrows(ResponseStatusException.class,()->mapper.map(data,mapping("Absent",null,null,"yyyy-MM-dd")));
        assertThrows(ResponseStatusException.class,()->mapper.map(data,mapping("Amount","Description",null,"yyyy-MM-dd")));
        assertThrows(ResponseStatusException.class,()->mapper.map(data,mapping("Amount",null,null,"MM/dd/yyyy")));
    }
}
