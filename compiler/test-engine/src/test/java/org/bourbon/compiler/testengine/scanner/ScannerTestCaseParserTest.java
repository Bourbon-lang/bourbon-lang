package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Source;
import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.TokenType;
import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.literal.NumberLiteral;
import org.bourbon.compiler.testengine.TestCaseError;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.*;

import java.util.List;
import java.util.stream.Gatherers;
import java.util.stream.Stream;

import static org.bourbon.compiler.TokenType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.DynamicContainer.dynamicContainer;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

public class ScannerTestCaseParserTest {

    static final String VALID_TEST_CASE = """
            ==========================================
            Test Case Token Parser Test -- happy cases
            ==========================================
            // Simple line comment skipped
            {}; "Hello"
            42 @,
            ---
            ---
            LEFT_BRACE @ 1
            RIGHT_BRACE } @ 2
            SEMICOLON ; @ 3 [34..35]
            STRING '"Hello"' "Hello" @ 5 [36..43]
            ---
            NUMBER 42 42.0 @ 1 [44..46]
            ERROR '@' @ 4
            error[SYN0001]: Unexpected character
              --> <VALID_TEST_CASE>:3:4
                |
              3 | 42 @
                |    ^ Unexpected symbol
                |
            COMMA @ 5
            ---
            EOF @ 1
            """;

    static final int HEADER_SEPARATOR_LENGTH = 42;
    static final int SOURCE_BLOCK_START = 3 * (HEADER_SEPARATOR_LENGTH + 1);
    static final int SOURCE_BLOCK_LENGTH = 49;
    static final int SOURCE_BLOCK_END = SOURCE_BLOCK_START + SOURCE_BLOCK_LENGTH;

    @Nested
    @DisplayName("Token Parser Test")
    class TokenParserTest {
        record Fixture(
                int testCaseLine,
                TokenType expectedType, String expectedLexeme, @Nullable Object expectedLiteral,
                int expectedLine, int expectedColumn,
                int expectedStartOffset, int expectedLength
        ) {}

        @TestFactory
        Stream<DynamicContainer> parseTokenContract() {
            var fixtures = List.of(
                    new Fixture(9, LEFT_BRACE, "{", null, 2, 1, 32, 1),
                    new Fixture(10, RIGHT_BRACE, "}", null, 2, 2, 33, 1),
                    new Fixture(11, SEMICOLON, ";", null, 2, 3, 34, 1),
                    new Fixture(12, STRING, "\"Hello\"", "Hello", 2, 5, 36, 7),
                    new Fixture(14, NUMBER, "42", NumberLiteral.parse("42.0"), 3, 1, 44, 2)
            );

            return fixtures.stream().map(f -> {
                var containerName = "Line " + f.testCaseLine() + ": " + f.expectedType();

                var source = Source.of(VALID_TEST_CASE).resetToLine(f.testCaseLine());
                var expected = TestCaseTokenParser.parse(source, f.expectedLine(), 32);

                if (expected != null) {
                    var token = expected.token();
                    var docSpan = expected.span();

                    return dynamicContainer(containerName, List.of(
                            expectTokenTypeEquals(f, token),
                            expectLexemeEquals(f, token),
                            expectLiteralEquals(f, token),
                            expectTargetLineEquals(f, token),
                            expectTargetColumnEquals(f, token),
                            expectTargetStartOffsetEquals(f, token),
                            expectTargetLengthEquals(f, token),
                            expectDocumentLineEquals(f, docSpan)
                    ));
                }

                // Fail as invalid
                return dynamicContainer(containerName, List.of(
                        failedToParseExpectedToken(f)
                ));
            });
        }

        private static @NonNull DynamicTest failedToParseExpectedToken(Fixture f) {
            return dynamicTest("Line %d: It parses %s".formatted(f.testCaseLine(), f.expectedType()),
                    () -> fail("Failed to parse expected token at line %d".formatted(f.testCaseLine())));
        }

        private static @NonNull DynamicTest expectDocumentLineEquals(Fixture f, SourceSpan docSpan) {
            return dynamicTest("Line %d: Expected token %s at source line=%s"
                            .formatted(f.testCaseLine(), f.expectedType(), f.expectedLength()),
                    () -> assertEquals(f.testCaseLine(), docSpan.line()));
        }

        private static @NonNull DynamicTest expectTargetLengthEquals(Fixture f, Token token) {
            return dynamicTest("Line %d: Expected token %s with length=%s"
                            .formatted(f.testCaseLine(), f.expectedType(), f.expectedLength()),
                    () -> assertEquals(f.expectedLength(), token.length()));
        }

        private static @NonNull DynamicTest expectTargetStartOffsetEquals(Fixture f, Token token) {
            return dynamicTest("Line %d: Expected token %s with startOffset=%s"
                            .formatted(f.testCaseLine(), f.expectedType(), f.expectedStartOffset()),
                    () -> assertEquals(f.expectedStartOffset(), token.startOffset()));
        }

        private static @NonNull DynamicTest expectTargetColumnEquals(Fixture f, Token token) {
            return dynamicTest("Line %d: Expected token %s with column=%s"
                            .formatted(f.testCaseLine(), f.expectedType(), f.expectedColumn()),
                    () -> assertEquals(f.expectedColumn(), token.column()));
        }

        private static @NonNull DynamicTest expectTargetLineEquals(Fixture f, Token token) {
            return dynamicTest("Line %s: Expected token %s with line=%s"
                            .formatted(f.testCaseLine(), f.expectedType(), f.expectedLine()),
                    () -> assertEquals(f.expectedLine(), token.line()));
        }

        private static @NonNull DynamicTest expectLiteralEquals(Fixture f, Token token) {
            if (f.expectedLiteral() != null) {
                return dynamicTest("Line %d: Expect token %s to have literal value %s"
                                .formatted(f.testCaseLine(), f.expectedType(), f.expectedLiteral()),
                        () -> assertEquals(f.expectedLiteral(), token.literal()));
            }
            return dynamicTest("Line %d: Expect token %s not to have a literal value"
                            .formatted(f.testCaseLine() , f.expectedType()),
                    () -> assertNull(token.literal()));
        }

        private static @NonNull DynamicTest expectLexemeEquals(Fixture f, Token token) {
            return dynamicTest("Line %d: Expect token %s with lexeme %s"
                            .formatted(f.testCaseLine(), f.expectedType(), f.expectedLexeme()),
                    () -> assertEquals(f.expectedLexeme(), token.lexeme()));
        }

        private static @NonNull DynamicTest expectTokenTypeEquals(Fixture f, Token token) {
            return dynamicTest("Line %d: Expecting %s as token type"
                            .formatted(f.testCaseLine(), f.expectedType()),
                    () -> assertEquals(f.expectedType(), token.type()));
        }
    }

    @Nested
    @DisplayName("Diagnostic Parser Test")
    class DiagnosticParserTest {
        final Source TEST = Source.named("<TEST>").of("""
                foo
                ...
                42 @
                ...
                $ $123
                """);

        final String DIAGNOSTIC_SINGLE_LABEL = """
                error[SYN0001]: Unexpected character
                  --> <TEST>:3:4
                    |
                  3 | 42 @
                    |    ^ Unexpected symbol
                    |
                """;

        final String DIAGNOSTIC_WIDE_SPAN_UNDERLINE = """
                error[SYN0003]: Invalid binary literal!
                  --> <TEST>:5:5
                    |
                  5 | $ $123
                    |   ^^^^ Invalid binary literal!
                    |
                """;

        final String DIAGNOSTIC_MULTI_LABEL = """
                error[SYN0003]: Failed to parse binary literal value
                  --> <TEST>:5:2
                    |
                  5 | $ $123
                    | ^ Missing binary digits after '$' prefix
                    |
                  5 | $ $123
                    |  ^ Expected binary digit
                    |
                """;

        final String DIAGNOSTIC_WARNING_SINGLE_LABEL = """
                warning[SYN0001]: Unused symbol
                  --> <TEST>:1:1
                    |
                  1 | foo
                    | ^ Unused
                    |
                """;
    }


    @Nested
    @DisplayName("Test Case Parser")
    class TestCaseParserTest {

        @Test
        void noExpectations() {
            var source = Source.named("<TEST>").of("""
                    ======
                    No expectations
                    ======
                    x = 10
                    y = 20
                    """);
            var testCase = parseTestCase(source);

            assertAll("ScannerTestCase",
                    () -> assertEquals(source.subSequence(7, 22), testCase.displayName(), "displayName"),
                    () -> assertEquals(source.subSequence(30, source.length()), testCase.input().content(), "input"),
                    () -> assertEquals(List.of(expectEof(source, testCase.input())), testCase.expectations(), "expectations")
            );
        }

        @Test
        void emptySource() {
            var source = Source.named("<TEST>").of("""
                    ======
                    Empty source
                    ======
                    ---
                    EOF @ 1
                    """);
            var testCase = parseTestCase(source);

            var l = source.lineOffsets();
            var offset = l.lineOffset(l.lines() - 1);
            var length = source.length() - offset;
            assertAll("ScannerTestCase",
                    () -> assertEquals(source.subSequence(7, 19), testCase.displayName(), "displayName"),
                    () -> assertEquals("", testCase.input().content(), "input"),
                    () -> assertEquals(
                            List.of(expectEof(source.spanAt(offset, length), testCase.input().spanAt(0, 0))),
                            testCase.expectations(),
                            "expectations")
            );
        }

        @Test
        void expectationsInSourceOrder() {
            var source = getSource();
            var testCase = parseTestCase(source);

            var expectations = testCase.expectations();

            assertAll("Test case expectations should be in source order",
                    expectations.stream()
                            .gather(Gatherers.windowSliding(2))
                            .map(x -> {
                                var a = x.getFirst().startOffset();
                                var b = x.getLast().startOffset();
                                return () -> assertEquals(b, Math.max(a, b), () -> "Expected %d <= %d".formatted(a, b));
                            }));
        }

        @Test
        void tokenFirstThenDiagnostic() {
            var source = getSource();
            var testCase = parseTestCase(source);

            var expectations = testCase.expectations();

            assertAll("Test case expectations should be in source order",
                    expectations.stream()
                            .gather(Gatherers.windowSliding(2))
                            .filter(x -> x.getFirst().startOffset() == x.getLast().startOffset())
                            .map(x -> () -> assertAll("Token first, then diagnostic",
                                    () -> assertInstanceOf(Expectation.ExpectedToken.class, x.getFirst()),
                                    () -> assertInstanceOf(Expectation.ExpectedDiagnostic.class, x.getLast()))));
        }

        private static Expectation.@NonNull ExpectedToken expectEof(Source testSource, Source input) {
            return expectEof(testSource.spanAt(testSource.length(), 0), input.spanAt(input.length(), 0));
        }
        private static Expectation.@NonNull ExpectedToken expectEof(SourceSpan testSource, SourceSpan eof) {
            return new Expectation.ExpectedToken(
                    new Token(EOF, "", null, eof.line(), eof.column(), eof.startOffset(), eof.length()),
                    testSource);
        }

        private ScannerTestCase parseTestCase(Source source) {
            var parser = new ScannerTestCaseParser(source);
            return Effects.handle(parser::parseTestCase)
                    .with(Catalog.Handler.class, Catalog.builder()
                            .add(DiagnosticCode::standardErrorCodes)
                            .add(TestCaseError.class)
                            .build())
                    .get();
        }
    }

    private static @NonNull Source getSource() {
        return Source.named("<VALID_TEST_CASE>").of(VALID_TEST_CASE);
    }

    private static void assumeStartsWithHeader(String testCase, int separatorLength) {
        Assumptions.assumeTrue(testCase.startsWith("=".repeat(separatorLength) + '\n'),
                "Test case starts with header separator of length " + separatorLength);
    }

    private static void assumeSourceBlockBetweenSeparators(String testCase, int headerSeparatorLength,
                                                           int sourceBlockStart, int sourceBlockEnd) {
        var expectedHeaderSeparator = "=".repeat(headerSeparatorLength) + '\n';

        boolean hasHeaderBlockEndSeparatorBeforeStart = testCase.startsWith(expectedHeaderSeparator,
                sourceBlockStart - expectedHeaderSeparator.length());
        Assumptions.assumeTrue(hasHeaderBlockEndSeparatorBeforeStart, "Test case source block starts after header " +
                "separator:\n"
                + "Expected: " + escape(expectedHeaderSeparator) + "\n"
                + "Actual:   " + escape(testCase.substring(sourceBlockStart - headerSeparatorLength, sourceBlockEnd)));

        boolean hasAssertionBlockSeparatorAfterEnd = testCase.startsWith("---\n", sourceBlockEnd);
        Assumptions.assumeTrue(hasAssertionBlockSeparatorAfterEnd, "Test case source block is followed by assertion " +
                "block separator");
    }

    private static String escape(String s) {
        return s.replace("\n", "\\n");
    }

}

