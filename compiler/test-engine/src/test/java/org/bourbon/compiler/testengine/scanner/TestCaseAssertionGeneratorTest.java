package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.SourceSpan.SourceName;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.TokenType;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.diagnostic.code.SyntaxError;
import org.bourbon.compiler.literal.NumberLiteral;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TestCaseAssertionGeneratorTest {

    @Test
    void emptyActualsProducesEmptyString() {
        assertEquals("", TestCaseAssertionGenerator.generateAssertions(List.of()));
    }

    @Test
    void alignsConsecutiveOperatorTokensAndInsertsLineSeparators() {
        List<Actual> actuals = List.of(
                Actual.of(token(TokenType.LEFT_PAREN, "(", null, 2, 1)),
                Actual.of(token(TokenType.LEFT_BRACE, "{", null, 2, 3)),
                Actual.of(token(TokenType.LEFT_BRACKET, "[", null, 2, 5)),
                Actual.of(token(TokenType.RIGHT_BRACKET, "]", null, 2, 7)),
                Actual.of(token(TokenType.RIGHT_BRACE, "}", null, 2, 9)),
                Actual.of(token(TokenType.RIGHT_PAREN, ")", null, 2, 11)),
                Actual.of(token(TokenType.PLUS, "+", null, 5, 1)),
                Actual.of(token(TokenType.MINUS, "-", null, 5, 3))
        );

        String expected = """
                ---
                LEFT_PAREN    @  1
                LEFT_BRACE    @  3
                LEFT_BRACKET  @  5
                RIGHT_BRACKET @  7
                RIGHT_BRACE   @  9
                RIGHT_PAREN   @ 11
                ---
                ---
                ---
                PLUS  @ 1
                MINUS @ 3""";

        assertEquals(expected, TestCaseAssertionGenerator.generateAssertions(actuals));
    }

    @Test
    void alignsNumericLiteralsByDecimalPoint() {
        List<Actual> actuals = List.of(
                Actual.of(numberToken("0.0", "0.0", 1, 1)),
                Actual.of(numberToken("1.5", "1.5", 1, 5)),
                Actual.of(numberToken("123.456", "123.456", 1, 9)),
                Actual.of(numberToken("1_000.000_1", "1000.0001", 1, 17)),
                Actual.of(numberToken("1e+5", "100000.0", 1, 29)),
                Actual.of(numberToken("1e-5", "0.00001", 1, 34)),
                Actual.of(numberToken("1.23E+10", "12300000000.0", 1, 39)),
                Actual.of(numberToken("123.45e-3", "0.12345", 1, 48))
        );

        String expected = """
                NUMBER "0.0"                   0.0     @  1
                NUMBER "1.5"                   1.5     @  5
                NUMBER "123.456"             123.456   @  9
                NUMBER "1_000.000_1"        1000.0001  @ 17
                NUMBER "1e+5"             100000.0     @ 29
                NUMBER "1e-5"                  0.00001 @ 34
                NUMBER "1.23E+10"    12300000000.0     @ 39
                NUMBER "123.45e-3"             0.12345 @ 48""";

        assertEquals(expected, TestCaseAssertionGenerator.generateAssertions(actuals));
    }

    @Test
    void breaksClusterWhenTokenColumnStructureChangesOnSameLine() {
        List<Actual> actuals = List.of(
                Actual.of(token(TokenType.LEFT_PAREN, "(", null, 1, 1)),
                Actual.of(token(TokenType.LEFT_BRACKET, "[", null, 1, 2)),
                Actual.of(numberToken("1.5", "1.5", 1, 4)),
                Actual.of(numberToken("12.34", "12.34", 1, 8)),
                Actual.of(token(TokenType.STRING, "\"hi\"", "hi", 1, 14)),
                Actual.of(token(TokenType.RIGHT_BRACKET, "]", null, 1, 19))
        );

        String expected = """
                LEFT_PAREN   @ 1
                LEFT_BRACKET @ 2
                NUMBER "1.5"    1.5  @ 4
                NUMBER "12.34" 12.34 @ 8
                STRING '"hi"' "hi" @ 14
                RIGHT_BRACKET @ 19""";

        assertEquals(expected, TestCaseAssertionGenerator.generateAssertions(actuals));
    }

    @Test
    void breaksClusterWhenFindingAppearsBetweenTokens() {
        var finding = Finding.of(SyntaxError.UnexpectedCharacter)
                .at(SpanName.primary, new SourceSpan(SourceName.of("test.bourbon"), 1, 3, 2, 1))
                .build();

        List<Actual> actuals = List.of(
                Actual.of(token(TokenType.LEFT_PAREN, "(", null, 1, 1)),
                Actual.of(finding),
                Actual.of(token(TokenType.RIGHT_BRACKET, "]", null, 1, 5))
        );

        String expected = """
                LEFT_PAREN @ 1
                finding[SYN0001]
                RIGHT_BRACKET @ 5""";

        assertEquals(expected, TestCaseAssertionGenerator.generateAssertions(actuals));
    }

    private static Token token(TokenType type, String lexeme, Object literal, int line, int column) {
        return new Token(type, lexeme, literal, line, column, column - 1, lexeme.length());
    }

    private static Token numberToken(String lexeme, String decimalValue, int line, int column) {
        return token(TokenType.NUMBER, lexeme, NumberLiteral.of(new BigDecimal(decimalValue)), line, column);
    }
}
