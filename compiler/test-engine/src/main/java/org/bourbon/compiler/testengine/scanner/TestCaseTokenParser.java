package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Source;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.TokenType;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.literal.NumberLiteral;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedToken;
import org.bourbon.compiler.testengine.scanner.ScannerTestCaseParserError.ErrorReporter;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.TestInstantiationException;

public class TestCaseTokenParser {

    private final Source source;
    private final int lineNumber;
    private final int lineOffset;

    private final Errors report;

    private TestCaseTokenParser(Source source, int lineNumber, int lineOffset) {
        this.source = source;
        this.lineNumber = lineNumber;
        this.lineOffset = lineOffset;

        this.report = new Errors(source);
    }

    public static @Nullable ExpectedToken parse(Source source, int lineNumber, int lineOffset) {
        return new TestCaseTokenParser(source, lineNumber, lineOffset).parseToken();
    }

    private @Nullable ExpectedToken parseToken() {
        int tokenStart = source.start();
        var type = conumeTokenType();
        if (type == null) {
            return null;
        }

        var lexeme = consumeLexeme();
        if (lexeme == null) {
            lexeme = type.getDefaultLexeme();
            if (lexeme == null) {
                throw report.lexemeExpected(type);
            }
        }

        var literal = consumeLiteral(type);
        if (literal == null) {
            literal = parseLiteral(type, lexeme);
        }

        consumeAtCharacter();

        int columnNumber = consumeNumber("column number");

        int startOffset = lineOffset + columnNumber - 1;
        int length = lexeme.length();

        char c = skipWhitespace();
        if (c == '[') {
            source.tokenStart();
            startOffset = consumeNumber("start offset");
            consumeRangeSeparator();
            int endOffset = consumeNumber("end offset");
            length = endOffset - startOffset;
            consumeClosingBracket();
            c = skipWhitespace();
        }

        if (c != '\n' && c != '\0') {
            throw report.expectedSpanRangeStart();
        }

        var token = new Token(type, lexeme, literal, lineNumber, columnNumber, startOffset, length);
        var span = source.spanAt(tokenStart, source.current() - tokenStart);
        return new ExpectedToken(span, token);
    }

    private void consumeClosingBracket() {
        if (!source.match(']')) {
            throw report.expectedSpanRangeEnd();
        }
        source.tokenStart();
    }

    private void consumeRangeSeparator() {
        if (!source.match("..")) {
            throw report.expectedSpanRangeSeparator();
        }
        source.tokenStart();
    }

    private void consumeAtCharacter() {
        char c = requireNotEnd(skipWhitespace());
        if (c != '@')
            throw report.expectedAtSymbol();
        source.tokenStart();
    }

    private int consumeNumber(String numberRole) {
        char c = requireNotEnd(skipWhitespace());
        if (!isDigit(c))
            throw report.numericValueExpected(numberRole);
        while (!isAtEnd() && isDigit(source.peek()))
            source.advance();
        String lexeme = source.lexeme();
        source.tokenStart();
        return Integer.parseInt(lexeme);
    }

    private static boolean isDigit(char c) {
        return '0' <= c && c <= '9';
    }

    private @Nullable Object consumeLiteral(TokenType type) {
        String lexeme = consumeLexeme();
        if (lexeme == null)
            return null;
        if (lexeme.isBlank())
            return null;

        if (lexeme.startsWith("\"") && lexeme.endsWith("\"")) {
            lexeme = lexeme.substring(1, lexeme.length() - 1);
        } else if (lexeme.startsWith("'") && lexeme.endsWith("'")) {
            lexeme = lexeme.substring(1, lexeme.length() - 1);
        }

        return parseLiteral(type, lexeme);
    }

    private @Nullable Object parseLiteral(TokenType type, String lexeme) {
        return switch (type) {
            case STRING -> lexeme;
            case NUMBER -> NumberLiteral.parse(lexeme);
            default -> null;
        };
    }

    private @Nullable String consumeLexeme() {
        char c = requireNotEnd(skipWhitespace());

        if (c == '\'' || c == '"')
            return consumeString(c);
        if (c == '\\')
            return consumeEscapeChar();
        if (c == '@') {
            source.tokenReset();
            return null;
        }

        while (!isAtEnd() && !isWhitespace()) {
            if (source.peek('@')) {
                break;
            }

            source.advance();
        }

        String lexeme = source.lexeme();
        source.tokenStart();
        return lexeme;
    }

    private @Nullable TokenType conumeTokenType() {
        char c = skipWhitespace();
        if (isAtEnd()) {
            source.tokenStart();
            return null;
        }

        if (!Character.isJavaIdentifierStart(c)) {
            while (!isAtEnd() && !isWhitespace())
                source.advance();
            throw report.tokenNameExpected();
        }

        while (!isAtEnd() && Character.isJavaIdentifierPart(source.peek()))
            source.advance();
        try {
            TokenType tokenType = TokenType.valueOf(source.lexeme());
            source.tokenStart();
            return tokenType;
        } catch (IllegalArgumentException e) {
            throw report.unrecognizedToken();
        }
    }

    private char requireNotEnd(char c) {
        if (c == '\n')
            throw report.unexpectedEndOfLine();

        if (c == '\0')
            throw report.unexpectedEndOfInput();

        return c;
    }

    private char skipWhitespace() {
        while (!isAtEnd() && isWhitespace())
            source.advance();
        source.tokenStart();
        return source.advance();
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean isAtEnd() {
        return source.isAtEnd() || source.peek('\n');
    }

    private boolean isWhitespace() {
        return Character.isWhitespace(source.peek());
    }

    private String consumeString(char quote) {
        int start = source.start();
        StringBuilder s = new StringBuilder();
        while (!source.isAtEnd()) {
            char c = source.advance();
            if (c == quote) {
                s.append(source.subSequence(start, source.current()));
                source.tokenStart();
                return stripQuotes(s.toString());
            }

            if (c == '\\') {
                s.append(source.subSequence(start, source.current()));
                s.append(readEscapeChar());
                start = source.current();
            }

            if (c == '\n') {
                throw report.unexpectedEndOfLine();
            }
        }

        throw report.unexpectedEndOfInput();
    }

    private String stripQuotes(String string) {
        if (string.startsWith("'") && string.endsWith("'") || string.startsWith("\"") && string.endsWith("\"")) {
            return string.substring(1, string.length() - 1);
        }
        return string;
    }

    private String consumeEscapeChar() {
        var c = readEscapeChar();
        source.tokenStart();
        return String.valueOf(c);
    }

    private char readEscapeChar() {
        if (source.isAtEnd())
            throw new IllegalStateException("Unexpected end of input");
        if (source.peek() == '\n')
            throw new IllegalStateException("Unexpected newline");
        char c = source.advance();
        return switch (c) {
            case '0' -> '\0'; // Null character
            case 't' -> '\t'; // Tab character
            case 'b' -> '\b'; // Backspace character
            case 'n' -> '\n'; // Newline character
            case 'r' -> '\r'; // Carriage return character
            case 'f' -> '\f'; // Form feed character
            default -> c;
        };
    }

    private record Errors(Source source) implements ErrorReporter {

        TestInstantiationException tokenNameExpected() {
            return error(Advisory.error(TestCaseTokenParserError.InvalidTokenName)
                    .with(primary("Token type name expected!")));
        }

        TestInstantiationException unexpectedEndOfLine() {
            return error(Advisory.error(ScannerTestCaseParserError.UnexpectedEndOfLine)
                    .with(primary("Unexpected end of line")));
        }

        TestInstantiationException unexpectedEndOfInput() {
            return error(Advisory.error(ScannerTestCaseParserError.UnexpectedEndOfFile)
                    .with(primary("Unexpected end of file")));
        }

        TestInstantiationException unrecognizedToken() {
            return error(Advisory.error(TestCaseTokenParserError.UnrecognisedToken)
                    .with(primary("Unrecognized token type")));
        }

        TestInstantiationException lexemeExpected(TokenType type) {
            return error(Advisory.error(TestCaseTokenParserError.MissingLexeme)
                    .with(primary("%s token assertion requires a lexeme".formatted(type))));
        }

        TestInstantiationException numericValueExpected(String numberRole) {
            return error(Advisory.error(ScannerTestCaseParserError.NumericValueExpected)
                    .with(primary("Token %s expected".formatted(numberRole))));
        }

        TestInstantiationException expectedAtSymbol() {
            return error(Advisory.error(TestCaseTokenParserError.MissingAtSymbol)
                    .with(primary("Expected '@' symbol before token location")));
        }

        TestInstantiationException expectedSpanRangeStart() {
            return error(Advisory.error(TestCaseTokenParserError.InvalidSpanRangeStart)
                    .with(primary("Span range should start with '['")));
        }

        TestInstantiationException expectedSpanRangeSeparator() {
            return error(Advisory.error(TestCaseTokenParserError.InvalidRangeSeparator)
                    .with(primary("Expected '..' as span range separator")));
        }

        TestInstantiationException expectedSpanRangeEnd() {
            return error(Advisory.error(TestCaseTokenParserError.InvalidSpanRangeEnd)
                    .with(primary("Missing closing bracket ']'")));
        }
    }
}
