package org.bourbon.compiler;

import org.bourbon.compiler.diagnostic.Diagnostic.InternalError;
import org.bourbon.compiler.diagnostic.Diagnostic.ScannerDiagnostic;
import org.bourbon.compiler.literal.NumberLiteral;
import org.bourbon.compiler.literal.NumberLiteralFormatError;
import org.bourbon.compiler.literal.NumberLiteralFormatError.Detail.*;

import java.util.List;

import static org.bourbon.compiler.TokenType.*;

/// The Scanner class is responsible for tokenizing the source code.
/// It reads the input stream and breaks it down into tokens.
public class Scanner {

    private final Source source;

    public static List<Token> scanTokens(Source source) {
        var scanner = new Scanner(source);
        return scanner.scanTokens();
    }

    public Scanner(Source source) {
        this.source = source;
    }

    public List<Token> scanTokens() {
        var sink = TokenBuffer.ofInputSize(source.length());
        scanTokens(sink);
        return sink.build(source).toList();
    }

    public void scanTokens(TokenSink sink) {
        while (!source.isAtEnd()) {
            source.tokenStart();
            var type = scanNextToken();
            sink.accept(type, source.current() - source.start());
        }

        source.tokenStart();
        sink.accept(EOF, 0);
    }

    private TokenType scanNextToken() {
        char c = advance();
        return switch (c) {

            //<editor-fold desc="Parser Trivia (whitespace, comments and newlines)">

            //<editor-fold desc="Whitespace">
            case '\n' -> NEWLINE;
            case '\r' -> {
                match('\n');
                yield NEWLINE;
            }

            case ' ', '\t' -> {
                while (peek(' ') || peek('\t')) advance();
                yield WHITESPACE;
            }

            //</editor-fold>

            //<editor-fold desc="2.2 Comments">
            case '/' -> {
                if (match('/')) {
                    while (!peek('\n') && !peek('\r') && !isAtEnd()) advance();
                    yield LINE_COMMENT;
                } else if (match('*')) {
                    yield multiLineComment();
                } else if (match('=')) {
                    yield SLASH_EQUAL;
                } else {
                    yield SLASH;
                }
            }
            //</editor-fold>

            //</editor-fold>

            // <editor-fold desc="Operators and delimiters (from Ceylon spec)">

            // <editor-fold desc="Single char tokens: , : ; { } ( ) [ ] ` ^ ">
            case ',' -> COMMA;
            case ':' -> COLON;
            case ';' -> SEMICOLON;
            case '{' -> LEFT_BRACE;
            case '}' -> RIGHT_BRACE;
            case '(' -> LEFT_PAREN;
            case ')' -> RIGHT_PAREN;
            case '[' -> LEFT_BRACKET;
            case ']' -> RIGHT_BRACKET;
            case '`' -> BACKTICK;
            case '^' -> CARET;
            // </editor-fold>

            // <editor-fold desc="Operators: ? ?. % %= ~ ~= ">
            case '?' -> doubleToken(QUESTION, '.', QUESTION_DOT);
            case '%' -> doubleToken(PERCENT, '=', PERCENT_EQUAL);
            case '~' -> doubleToken(TILDE, '=', TILDE_EQUAL);
            // </editor-fold>

            // <editor-fold desc="Operators: < > <= >= <=>">
            case '>' -> doubleToken(GREATER, '=', GREATER_EQUAL);
            case '<' -> match('=')
                    ? (match('>') ? LESS_EQUAL_GREATER : LESS_EQUAL)
                    : LESS;
            // </editor-fold>

            // <editor-fold desc="Operators: . .. ... ">
            case '.' -> match('.')
                    ? match('.') ? TRIPLE_DOT : DOT_DOT
                    : DOT;
            // </editor-fold>

            // <editor-fold desc="Operators: + ++ += ">
            case '+' -> match('+')
                    ? PLUS_PLUS
                    : match('=') ? PLUS_EQUAL : PLUS;
            // </editor-fold>

            // <editor-fold desc="Operators: - -- -= -> ">
            case '-' ->
                match('-') ? MINUS_MINUS
                : match('=') ? MINUS_EQUAL
                : match('>') ? THIN_ARROW
                : MINUS;
            // </editor-fold>

            // <editor-fold desc="Operators: & && &&= &= ">
            case '&' -> match('&')
                    ? match('=') ? AMPERSAND_AMPERSAND_EQUAL : AMPERSAND_AMPERSAND
                    : match('=') ? AMPERSAND_EQUAL : AMPERSAND;
            // </editor-fold>

            // <editor-fold desc="Operators: | || ||= |= ">
            case '|' -> match('|')
                    ? match('=') ? PIPE_PIPE_EQUAL : PIPE_PIPE
                    : match('=') ? PIPE_EQUAL : PIPE;
            // </editor-fold>

            // <editor-fold desc="Operators: = == === => ">
            case '=' -> match('=')
                    ? match('=') ? TRIPLE_EQUAL : EQUAL_EQUAL
                    : match('>') ? FAT_ARROW : EQUAL;
            // </editor-fold>

            // <editor-fold desc="Operators: * ** *. *= ">
            case '*' -> match('*') ? STAR_STAR
                    : match('.') ? STAR_DOT
                    : match('=') ? STAR_EQUAL
                    : STAR;
            // </editor-fold>

            // <editor-fold desc="Operators: ! != !== ">
            case '!' -> match('=')
                    ? match('=') ? BANG_EQUAL_EQUAL : BANG_EQUAL
                    : BANG;
            // </editor-fold>

            // </editor-fold>

            case '#' -> hexadecimalNumber();
            case '$' -> binaryNumber();

            default -> {
                if (isDigit(c)) yield decimalNumber();

                ScannerDiagnostic.unexpectedCharacter(source.currentSpan());
                yield ERROR;
            }
        };
    }

    private TokenType hexadecimalNumber() {
        consumeAlphanumericCharacters();
        return parseNumberToken(source.lexeme());
    }

    private TokenType binaryNumber() {
        consumeAlphanumericCharacters();
        return parseNumberToken(source.lexeme());
    }

    private TokenType decimalNumber() {
        greedyDecimalNumberScan();
        return parseNumberToken(source.lexeme());
    }

    private void consumeAlphanumericCharacters() {
        while (!isAtEnd() && (isAlphaNumeric(peek()) || peek('_'))) advance();
    }

    private void consumeNumericCharacters() {
        while (!isAtEnd() && (isDigit(peek()) || peek('_'))) advance();
    }

    private void greedyDecimalNumberScan() {
        consumeNumericCharacters();

        while (!isAtEnd()) {
            // Case A: Decimal point followed by digit (e.g .5 in 1.5, or .3 in 1.2.3)
            if (peek('.') && isDigit(peekNext())) {
                advance(); // consume '.'
                consumeNumericCharacters();
            }

            // Case B: Exponent with mandatory sign (e.g. e+5 in 1.2e+5, or e+3 in 1e+2e+3)
            else if ((peek('e') || peek('E')) && (peekNext() == '+' || peekNext() == '-')) {
                advance(); // consume 'e' or 'E'
                advance(); // consume '+' or '-'
                consumeNumericCharacters();
            }

            // Case C: Magnitude suffixes, attached letters, or misplaced digits (e.g. k in 1k, or ms in 100ms)
            else if (isAlphaNumeric(peek()) || peek('_')) {
                advance();
            }

            // Case D: Hit an operator (+, -, *, /), punctuation (,, ;), or whitespace -> STOP!
            else {
                break;
            }
        }
    }

    private TokenType parseNumberToken(String string) {
        if (!string.isEmpty()) {
            try {
                var value = NumberLiteral.parse(string);
                if (value != null) return NUMBER;
            } catch (NumberLiteralFormatError error) {
                switch (error.getDetail()) {
                    case MissingDigitsAfterPrefix detail -> {
                        var base = detail.base();
                        var prefix = source.currentSpan();
                        var primary = source.spanAt(prefix.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Failed to parse " + base.toLowerCase() + " literal value",
                                Label.of(prefix, "Missing " + base.toLowerCase() + " digits after '" + detail.prefix() + "' prefix"),
                                Label.primaryOf(primary, "One or more " + base.toLowerCase() + " digits (" + base.validDigits() + ") expected!"));
                    }
                    case MissingDecimalDigits detail -> {
                        var literal = source.currentSpan();
                        var invalid = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Failed to parse decimal literal value",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.primaryOf(invalid, "Missing decimal digits!"));
                    }
                    case InvalidDigit detail -> {
                        var base = detail.base();
                        var literal = source.currentSpan();
                        var digit = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Failed to parse " + base.toLowerCase() + " literal value",
                                Label.of(literal, "Invalid " + base.toLowerCase() + " literal!"),
                                Label.primaryOf(digit, "'" + detail.character() + "' is not a valid " + base.toLowerCase() + " digit (" + base.validDigits() + ")!"));
                    }
                    case MultipleDecimalPoints detail -> {
                        var literal = source.currentSpan();
                        var digit = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Multiple decimal points in numeric literal",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.primaryOf(digit, "Second decimal point '.' is not allowed"));
                    }
                    case MissingDigitsAfterDecimalPoint detail -> {
                        var literal = source.currentSpan();
                        var digit = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Missing digits after decimal point",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.primaryOf(digit, "Expected digits after decimal point"));
                    }
                    case MissingExponentSign detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var missing = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Missing sign in decimal exponent",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.of(exponent, "Malformed exponent"),
                                Label.primaryOf(missing, "Missing exponent sign"));
                    }
                    case MissingExponentDigits detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var missing = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Missing digits in decimal exponent",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.of(exponent, "Malformed exponent"),
                                Label.primaryOf(missing, "Missing digits in decimal exponent"));
                    }
                    case MultipleExponents detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var secondExponentStart = source.spanAt(literal.startOffset() + detail.offset(), 1);
                        ScannerDiagnostic.numericLiteralError(
                                "Multiple exponents in decimal literal",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.of(exponent, "Malformed exponent"),
                                Label.primaryOf(secondExponentStart, "Second exponent 'e' is not allowed"));
                    }
                    case InvalidExponentDigits detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var invalid = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                "Invalid exponent digits in decimal exponent",
                                Label.of(literal, "Invalid decimal literal!"),
                                Label.of(exponent, "Malformed exponent"),
                                Label.primaryOf(invalid, "Invalid exponent digits"));
                    }
                    case MisplacedUnderscore detail -> {
                        var base = detail.base();
                        var placement = detail.placement();
                        var message = switch (placement) {
                            case LEADING -> "Underscore is not allowed at the start of a " + base.toLowerCase() + " literal";
                            case TRAILING -> "Underscore is not allowed at the end of a " + base.toLowerCase() + " literal";
                            case DOUBLE -> "Double underscore is not allowed in a " + base.toLowerCase() + " literal";
                            case BEFORE_DECIMAL_POINT -> "Underscore is not allowed immediately before decimal point '.'";
                            case AFTER_DECIMAL_POINT -> "Underscore is not allowed immediately after decimal point '.'";
                        };
                        var literal = source.currentSpan();
                        var underscore = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        ScannerDiagnostic.numericLiteralError(
                                message,
                                Label.of(literal, "Invalid " + base.toLowerCase() + " literal!"),
                                Label.primaryOf(underscore, switch (placement) {
                                    case BEFORE_DECIMAL_POINT -> "Invalid underscore before decimal point";
                                    case AFTER_DECIMAL_POINT -> "Invalid underscore after decimal point";
                                    default -> "Invalid " + placement.toLowerCase() + " underscore";
                                }));
                    }
                }

                return ERROR;
            }
        }

        InternalError.unexpectedCompilerError(source.currentSpan(), "Failed to parse numeric literal");
        return ERROR;
    }

    private TokenType multiLineComment() {
        int depth = 1;
        while (depth > 0 && !isAtEnd()) {
            switch (advance()) {
                case '*' -> {
                    if (match('/')) depth--;
                }
                case '/' -> {
                    if (match('*')) depth++;
                }
            }
        }

        if (depth > 0) {
            ScannerDiagnostic.unbalancedMultilineComment(
                    source.spanAt(source.start(), 2),
                    source.spanAt(source.current(), 0));
            return ERROR;
        }

        return BLOCK_COMMENT;
    }

    private TokenType doubleToken(TokenType singleToken, char secondChar, TokenType doubleToken) {
        return match(secondChar) ? doubleToken : singleToken;
    }

    private boolean isAlphaNumeric(char c) {
        return isDigit(c) || isAlpha(c);
    }

    private boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private boolean isAlpha(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    //<editor-fold desc="Scanner delegate methods">

    private boolean isAtEnd() {
        return source.isAtEnd();
    }

    private char advance() {
        return source.advance();
    }

    private boolean match(char c) {
        return source.match(c);
    }

    private char peek() {
        return source.peek();
    }

    private boolean peek(char c) {
        return source.peek(c);
    }

    private char peekNext() {
        return source.peekNext();
    }

    //</editor-fold>

}
