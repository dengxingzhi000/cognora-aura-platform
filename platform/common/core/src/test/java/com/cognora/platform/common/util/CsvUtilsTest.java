package com.cognora.platform.common.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvUtilsTest {

    @Test
    void parsesQuotedFieldsWithCommasAndEscapedQuotes() {
        List<List<String>> rows = CsvUtils.parse("a,b\n\"x,y\",\"he said \"\"hi\"\"\"\n");

        assertEquals(2, rows.size());
        assertEquals(List.of("a", "b"), rows.get(0));
        assertEquals(List.of("x,y", "he said \"hi\""), rows.get(1));
    }

    @Test
    void parsesCrLfAndEmptyFields() {
        List<List<String>> rows = CsvUtils.parse("a,,c\r\nd,e,f\r\n");

        assertEquals(List.of("a", "", "c"), rows.get(0));
        assertEquals(List.of("d", "e", "f"), rows.get(1));
    }

    @Test
    void escapesFormulaInjectionAndQuotes() {
        assertEquals("'=cmd()", CsvUtils.escape("=cmd()"));
        assertEquals("\"a,b\"", CsvUtils.escape("a,b"));
        assertEquals("\"a\"\"b\"", CsvUtils.escape("a\"b"));
        assertTrue(CsvUtils.escape("@sum").startsWith("'"));
    }

    @Test
    void stripsUtf8Bom() {
        List<List<String>> rows = CsvUtils.parse("\uFEFFa,b\n1,2\n");

        assertEquals(2, rows.size());
        assertEquals(List.of("a", "b"), rows.get(0));
        assertEquals(List.of("1", "2"), rows.get(1));
    }

    @Test
    void quoteInsideUnquotedFieldIsTreatedAsLiteral() {
        List<List<String>> rows = CsvUtils.parse("a\"b,c\n");

        assertEquals(List.of("a\"b", "c"), rows.get(0));
    }

    @Test
    void ignoresBlankLines() {
        List<List<String>> rows = CsvUtils.parse("a,b\n\n  \nc,d\n\n");

        assertEquals(2, rows.size());
        assertEquals(List.of("a", "b"), rows.get(0));
        assertEquals(List.of("c", "d"), rows.get(1));
    }

    @Test
    void escapesFormulaWithLeadingWhitespace() {
        assertEquals("  '=cmd()", CsvUtils.escape("  =cmd()"));
        assertEquals("\t'+sum(1)", CsvUtils.escape("\t+sum(1)"));
    }

    @Test
    void escapesFormulaOnSubsequentLinesOfMultilineField() {
        assertEquals("\"hello\n'=cmd()\"", CsvUtils.escape("hello\n=cmd()"));
        assertEquals("\"line1\r\n'-2\"", CsvUtils.escape("line1\r\n-2"));
    }

    @Test
    void handlesNullAndEmptyValues() {
        assertTrue(CsvUtils.parse(null).isEmpty());
        assertEquals("", CsvUtils.escape(null));
        assertEquals("", CsvUtils.escape(""));
    }

    @Test
    void roundTripsEscapedFields() {
        String original = "a,b\"c\nd";
        String escaped = CsvUtils.escape(original);

        assertEquals(List.of(List.of(original)), CsvUtils.parse(escaped));
    }

    @Test
    void strictParseAcceptsValidContentWithBomAndBlankLines() {
        List<List<String>> rows = CsvUtils.parseStrict("\uFEFFa,b\n\n\"x,y\",\"he said \"\"hi\"\"\"\r\n");

        assertEquals(2, rows.size());
        assertEquals(List.of("a", "b"), rows.get(0));
        assertEquals(List.of("x,y", "he said \"hi\""), rows.get(1));
    }

    @Test
    void strictParseRejectsUnclosedQuote() {
        assertThrows(IllegalArgumentException.class, () -> CsvUtils.parseStrict("a,\"unclosed\n"));
    }

    @Test
    void strictParseRejectsQuoteInsideUnquotedField() {
        assertThrows(IllegalArgumentException.class, () -> CsvUtils.parseStrict("a\"b,c\n"));
    }

    @Test
    void strictParseRejectsCharactersAfterClosingQuote() {
        assertThrows(IllegalArgumentException.class, () -> CsvUtils.parseStrict("\"a\"b,c\n"));
    }

    @Test
    void strictParseRejectsRaggedColumns() {
        assertThrows(IllegalArgumentException.class, () -> CsvUtils.parseStrict("a,b,c\n1,2\n"));
    }

    @Test
    void strictParseAllowsOmittedTrailingColumnsWhenConfigured() {
        List<List<String>> rows = CsvUtils.parseStrict(
                "username,password,realName,email\nzhangsan,Abcd1234!,张三\nlisi,Abcd1234!,李四,a@b.com\n",
                CsvUtils.ColumnPolicy.ALLOW_TRAILING_OMISSION);

        assertEquals(3, rows.size());
        assertEquals(List.of("zhangsan", "Abcd1234!", "张三"), rows.get(1));
        assertEquals(4, rows.get(2).size());
    }

    @Test
    void strictParseRejectsExtraColumnsWhenTrailingOmissionAllowed() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> CsvUtils.parseStrict("a,b\n1,2,3\n", CsvUtils.ColumnPolicy.ALLOW_TRAILING_OMISSION));
        assertTrue(ex.getMessage().contains("最多 2 列"));
    }

    @Test
    void strictParseStillRejectsMalformedQuotesWhenTrailingOmissionAllowed() {
        assertThrows(IllegalArgumentException.class,
                () -> CsvUtils.parseStrict("a,b\n\"unclosed,2\n", CsvUtils.ColumnPolicy.ALLOW_TRAILING_OMISSION));
    }

    @Test
    void strictParseRejectsNullColumnPolicy() {
        assertThrows(NullPointerException.class, () -> CsvUtils.parseStrict("a,b\n", null));
    }
}
