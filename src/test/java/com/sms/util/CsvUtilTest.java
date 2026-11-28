package com.sms.util;

import com.sms.exception.CsvException;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CsvUtilTest {

    @Test
    void parsesSimpleAndQuotedFields() {
        List<CsvUtil.CsvRecord> r = CsvUtil.parse("a,b,c\r\n\"x, y\",\"he said \"\"hi\"\"\",\n\n1,2,3");
        assertEquals(3, r.size());
        assertEquals(List.of("a", "b", "c"), r.get(0).fields());
        assertEquals(List.of("x, y", "he said \"hi\"", ""), r.get(1).fields());
        assertEquals(2, r.get(1).lineNumber());
        assertEquals(4, r.get(2).lineNumber());
    }

    @Test
    void quotedFieldMaySpanLines() {
        List<CsvUtil.CsvRecord> r = CsvUtil.parse("\"line1\nline2\",x\nnext,y");
        assertEquals("line1\nline2", r.get(0).fields().get(0));
        assertEquals(3, r.get(1).lineNumber());
    }

    @Test
    void emptyFieldsAndEmptyInput() {
        assertEquals(List.of("", "", ""), CsvUtil.parse(",,").get(0).fields());
        assertTrue(CsvUtil.parse("").isEmpty());
        assertTrue(CsvUtil.parse("\n\n").isEmpty());
        assertEquals(List.of(""), CsvUtil.parse("\"\"").get(0).fields());
    }

    @Test
    void unterminatedQuoteFails() {
        CsvException e = assertThrows(CsvException.class, () -> CsvUtil.parse("a\n\"open,b"));
        assertEquals(2, e.getLineNumber());
        assertTrue(e.getMessage().startsWith("Line 2"));
    }

    @Test
    void formattingRoundTrips() {
        List<String> values = List.of("plain", "with,comma", "with \"quote\"", "multi\nline", "");
        String line = CsvUtil.formatRecord(values);
        assertEquals(values, CsvUtil.parse(line).get(0).fields());
        assertEquals("a,,b", CsvUtil.formatRecord(Arrays.asList("a", null, "b")));
    }

    @Test
    void formulaInjectionIsNeutralised() {
        assertEquals("'=SUM(A1)", CsvUtil.escape("=SUM(A1)"));
        assertEquals("'@cmd", CsvUtil.escape("@cmd"));
        assertEquals("-5", CsvUtil.escape("-5"));
    }
}
