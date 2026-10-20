package org.bourbon.compiler;

import org.bourbon.compiler.Source.CharPredicate;
import org.bourbon.compiler.diagnostic.NumericLiteralError;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.diagnostic.code.CompilerBug;
import org.bourbon.compiler.diagnostic.code.SyntaxError;
import org.bourbon.compiler.literal.NumberLiteral;
import org.bourbon.compiler.literal.NumberLiteralFormatError;
import org.bourbon.compiler.literal.NumberLiteralFormatError.Detail.*;

import java.util.ArrayList;
import java.util.List;

import static org.bourbon.compiler.TokenType.*;

/**
 * The Scanner class is responsible for tokenizing the source code.
 * It reads the input stream and breaks it down into tokens.
 */
public class Scanner {

    private final Source source;
    private final List<Token> tokens = new ArrayList<>();

    public static List<Token> scanTokens(Source source) {
        var scanner = new Scanner(source);
        return scanner.scanTokens();
    }

    public Scanner(Source source) {
        this.source = source;
    }

    public List<Token> scanTokens() {
        if (!tokens.isEmpty() && !isAtEnd()) {
            // Calling scanner scanTokens() repeatedly on the same Source input
            // (Like in REPL session multi-line input evaluation), the
            // Source content may have grown compared to the previous call.
            // If so, remove the trailing EOF from the token list and resume
            // scanning as if the input was always the longer version.

            // Source cannot be modified other than by appending content,
            // so this is safe by construction.
            var lastToken = tokens.getLast();
            if (lastToken.type() == EOF) {
                tokens.removeLast();
            }
        }

        while (!source.isAtEnd()) {
            source.tokenStart();
            scanToken();
        }

        source.tokenStart();
        addToken(EOF);
        return tokens;
    }

    private void scanToken() {
        char c = advance();
        switch (c) {
            //<editor-fold desc="2.2 Comments">

            case '/' -> {
                if (match('/')) {
                    while (peek() != '\n' && !isAtEnd())
                        advance();
                    // ignore comment tokens for now
                } else if (match('*')) {
                    // Multi line comments
                    multiLineComment();
                } else if (match('=')) {
                    addToken(SLASH_EQUAL);
                } else {
                    addToken(SLASH);
                }
            }

            case '#' -> hexadecimalNumber();
            case '$' -> binaryNumber();

            //</editor-fold>

            // <editor-fold desc="2.5 Operators and delimiters (from Ceylon spec)">

            // <editor-fold desc="Single char tokens: , : ; { } ( ) [ ] ` ^ ">
            case ',' -> addToken(COMMA);
            case ':' -> addToken(COLON);
            case ';' -> addToken(SEMICOLON);
            case '{' -> addToken(LEFT_BRACE);
            case '}' -> addToken(RIGHT_BRACE);
            case '(' -> addToken(LEFT_PAREN);
            case ')' -> addToken(RIGHT_PAREN);
            case '[' -> addToken(LEFT_BRACKET);
            case ']' -> addToken(RIGHT_BRACKET);
            case '`' -> addToken(BACKTICK);
            case '^' -> addToken(CARET);
            // </editor-fold>

            // <editor-fold desc="Multi-char operators">

            // <editor-fold desc="Operators: ? ?. % %= ~ ~= ">
            case '?' -> addDoubleToken(QUESTION, '.', QUESTION_DOT);
            case '%' -> addDoubleToken(PERCENT, '=', PERCENT_EQUAL);
            case '~' -> addDoubleToken(TILDE, '=', TILDE_EQUAL);
            // </editor-fold>

            // <editor-fold desc="Operators: < > <= >= <=>">
            case '>' -> addDoubleToken(GREATER, '=', GREATER_EQUAL);
            case '<' -> {
                if (match('=')) {
                    addToken(match('>') ? LESS_EQUAL_GREATER : LESS_EQUAL);
                } else {
                    addToken(LESS);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: . .. ... ">
            case '.' -> {
                if (match('.')) {
                    if (match('.')) {
                        addToken(TRIPLE_DOT);
                    } else {
                        addToken(DOT_DOT);
                    }
                } else {
                    addToken(DOT);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: + ++ += ">
            case '+' -> {
                if (match('+')) {
                    addToken(PLUS_PLUS);
                } else if (match('=')) {
                    addToken(PLUS_EQUAL);
                } else {
                    addToken(PLUS);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: - -- -= ">
            case '-' -> {
                if (match('-')) {
                    addToken(MINUS_MINUS);
                } else if (match('=')) {
                    addToken(MINUS_EQUAL);
                } else if (match('>')) {
                    addToken(THIN_ARROW);
                } else {
                    addToken(MINUS);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: & && &&= &= ">
            case '&' -> {
                if (match('&')) {
                    if (match('=')) {
                        addToken(AMPERSAND_AMPERSAND_EQUAL);
                    } else {
                        addToken(AMPERSAND_AMPERSAND);
                    }
                } else if (match('=')) {
                    addToken(AMPERSAND_EQUAL);
                } else {
                    addToken(AMPERSAND);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: | || ||= |= ">
            case '|' -> {
                if (match('|')) {
                    if (match('=')) {
                        addToken(PIPE_PIPE_EQUAL);
                    } else {
                        addToken(PIPE_PIPE);
                    }
                } else if (match('=')) {
                    addToken(PIPE_EQUAL);
                } else {
                    addToken(PIPE);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: = == === => ">
            case '=' -> {
                if (match('=')) {
                    if (match('=')) {
                        addToken(TRIPLE_EQUAL);
                    } else {
                        addToken(EQUAL_EQUAL);
                    }
                } else if (match('>')) {
                    addToken(FAT_ARROW);
                } else {
                    addToken(EQUAL);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: * ** *. *= ">
            case '*' -> {
                if (match('*')) {
                    addToken(STAR_STAR);
                } else if (match('.')) {
                    addToken(STAR_DOT);
                } else if (match('=')) {
                    addToken(STAR_EQUAL);
                } else {
                    addToken(STAR);
                }
            }
            // </editor-fold>

            // <editor-fold desc="Operators: ! != !== ">
            case '!' -> {
                if (match('=')) {
                    addToken(match('=') ? BANG_EQUAL_EQUAL : BANG_EQUAL);
                } else {
                    addToken(BANG);
                }
            }
            // </editor-fold>

            // </editor-fold>

            // </editor-fold>

            // <editor-fold desc="2.1 Whitespace">
            case ' ', '\r', '\t', '\n' -> {
                // Ignore whitespace for now
            }
            // </editor-fold>

            // Rest
            default -> {
                if (isDigit(c)) {
                    decimalNumber();
                } else {
                    SyntaxError.unexpectedCharacter(source.currentSpan());
                }
            }
        }
    }

    private void hexadecimalNumber() {
        consumeAlphanumericCharacters();
        parseNumberToken(source.lexeme());
    }

    private void binaryNumber() {
        consumeAlphanumericCharacters();
        parseNumberToken(source.lexeme());
    }

    private void decimalNumber() {
        greedyDecimalNumberScan();
        parseNumberToken(source.lexeme());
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
            // Case A: Decimal point followed by digit (e.g. .5 in 1.5, or .3 in 1.2.3)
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

    private void parseNumberToken(String string) {
        if (!string.isEmpty()) {
            try {
                var value = NumberLiteral.parse(string);
                if (value != null) {
                    addToken(NUMBER, value);
                    return;
                }
            } catch (NumberLiteralFormatError e) {
                switch (e.getDetail()) {
                    case MissingDigitsAfterPrefix detail -> {
                        var base = detail.base();
                        var prefix = source.currentSpan();
                        var primary = source.spanAt(prefix.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MissingDigitsAfterPrefix.at(primary)
                                .tag(NumericLiteralError.base, base)
                                .tag(NumericLiteralError.character, detail.prefix())
                                .at(SpanName.prefix, prefix)
                                .register();
                    }
                    case MissingDecimalDigits detail -> {
                        var literal = source.currentSpan();
                        var invalid = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MissingDecimalDigits.at(invalid)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case InvalidDigit detail -> {
                        var base = detail.base();
                        var literal = source.currentSpan();
                        var digit = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.InvalidDigit.at(digit)
                                .tag(NumericLiteralError.character, detail.character())
                                .tag(NumericLiteralError.base, base)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case MultipleDecimalPoints detail -> {
                        var literal = source.currentSpan();
                        var digit = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MultipleDecimalPoints.at(digit)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case MissingDigitsAfterDecimalPoint detail -> {
                        var literal = source.currentSpan();
                        var digit = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MissingDigitsAfterDecimalPoint.at(digit)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case MissingExponentSign detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var missing = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MissingExponentSign.at(missing)
                                .at(NumericLiteralError.exponent, exponent)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case MissingExponentDigits detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var missing = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MissingExponentDigits.at(missing)
                                .at(NumericLiteralError.exponent, exponent)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case MultipleExponents detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var secondExponentStart = source.spanAt(literal.startOffset() + detail.offset(), 1);
                        NumericLiteralError.MultipleExponents.at(secondExponentStart)
                                .at(NumericLiteralError.exponent, exponent)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case InvalidExponentDigits detail -> {
                        var literal = source.currentSpan();
                        var exponent = source.spanAt(literal.startOffset() + detail.exponentOffset(), detail.exponentLength());
                        var invalid = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.InvalidExponentDigits.at(invalid)
                                .at(NumericLiteralError.exponent, exponent)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                    case MisplacedUnderscore detail -> {
                        var base = detail.base();
                        var placement = detail.placement();
                        var literal = source.currentSpan();
                        var underscore = source.spanAt(literal.startOffset() + detail.offset(), detail.length());
                        NumericLiteralError.MisplacedUnderscore.at(underscore)
                                .tag(NumericLiteralError.underscorePlacement, placement)
                                .tag(NumericLiteralError.base, base)
                                .at(SpanName.enclosing, literal)
                                .register();
                    }
                }

                addToken(ERROR);
                return;
            }
        }

        CompilerBug.unexpectedCompilerError(
                source.currentSpan(),
                "Failed to parse numeric literal");

        addToken(ERROR);
    }

    private void lineComment() {
        while (!peek('\n') && !isAtEnd()) advance();
    }

    private void multiLineComment() {
        var start = source.currentSpan();
        while (!isAtEnd()) {
            var c = advance();
            switch (c) {
                case '*' -> {
                    if (match('/')) {
                        return;
                    }
                }
                case '/' -> {
                    if (match('*')) {
                        multiLineComment();
                    }
                }
            }
        }

        SyntaxError.unbalancedMultilineComment(start, source.spanAt(source.current(), 1));
    }

    private void addToken(TokenType tokenType) {
        tokens.add(source.token(tokenType));
    }

    private void addToken(TokenType tokenType, Object value) {
        tokens.add(source.token(tokenType, value));
    }

    private void addDoubleToken(TokenType singleToken, char secondChar, TokenType doubleToken) {
        addToken(match(secondChar) ? doubleToken : singleToken);
    }

    private boolean isAlphaNumeric(char c) {
        return isDigit(c) || isAlpha(c);
    }

    private boolean isHexDigit(char c) {
        return isDigit(c) || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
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

    private boolean match(CharPredicate predicate) {
        return source.match(predicate);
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