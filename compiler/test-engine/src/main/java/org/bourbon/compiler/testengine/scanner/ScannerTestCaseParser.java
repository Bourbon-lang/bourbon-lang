package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.LineIndex;
import org.bourbon.compiler.Source;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.TokenType;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.testengine.scanner.ScannerTestCaseParserError.ErrorReporter;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.TestInstantiationException;

import java.util.ArrayList;
import java.util.List;

import static org.bourbon.compiler.testengine.scanner.ScannerTestCaseParserError.MissingDisplayName;
import static org.bourbon.compiler.testengine.scanner.ScannerTestCaseParserError.MissingSectionHeader;

public class ScannerTestCaseParser {

    public static final String HEADER_SEPARATOR_REGEX = "^={3,}$";
    public static final String TEST_CASE_SEPARATOR_REGEX = "^-{3,}$";

    private final Source source;

    private final List<Expectation> expectations = new ArrayList<>();
    private final boolean skipExpectations;

    private final Errors Report;

    public ScannerTestCaseParser(Source source) {
        this(source, false);
    }

    public ScannerTestCaseParser(Source source, boolean skipExpectations) {
        this.source = source;
        this.Report = new Errors(source);
        this.skipExpectations = skipExpectations;
    }

    public ScannerTestCase parseTestCase() {
        var displayName = consumeHeader();

        var source = consumeSource();
        var testCaseInput = source.source();
        if (!skipExpectations) {
            var lineOffsets = source.lineOffsets();

            if (!isAtEnd()) {
                consumeExpectations(lineOffsets);
            }
        }

        var namedSource = Source.named(this.source.name()).of(testCaseInput);
        return new ScannerTestCase(displayName, namedSource, expectations(source));
    }

    private List<Expectation> expectations(TestCaseSource source) {
        // Add EOF token to the end of token list
        var lastToken = lastExpectedToken();
        if (lastToken == null || !lastToken.hasType(TokenType.EOF)) {

            var lineOffsets = source.lineOffsets();
            int lineNumber = lineOffsets.lines();

            var eof = new Token(TokenType.EOF, "", null, lineNumber, 1, source.source().length(), 0);
            expectations.add(Expectation.of(eof).at(this.source.spanAt(this.source.length(), 0)));
        }

        return expectations;
    }

    private Expectation.@Nullable ExpectedToken lastExpectedToken() {
        if (!expectations.isEmpty()) {
            var it = expectations.listIterator(expectations.size());
            while (it.hasPrevious()) {
                var expectation = it.previous();
                if (expectation instanceof Expectation.ExpectedToken expectedToken) {
                    return expectedToken;
                }
            }
        }

        return null;
    }

    private void consumeExpectations(LineIndex lineIndex) {
        int lineNumber = 0;
        int lineOffset = 0;
        while (!isAtEnd()) {
            var line = skipEmptyLines();
            if (line.matches(TEST_CASE_SEPARATOR_REGEX)) {
                lineOffset = lineIndex.lineOffset(++lineNumber);
                source.tokenStart();
                continue;
            }

            if (line.stripLeading().startsWith("#")) {
                // This is a line comment. Skip it.
                source.tokenStart();
                continue;
            }

            if (lineNumber == 0) throw Report.expectLineSeparator();

            source.tokenReset();
            if (TestCaseFindingParser.isDiagnosticStart(source)) {
                expectations.add(consumeFinding(lineNumber, lineOffset));
            } else {
                var token = consumeToken(lineNumber, lineOffset);
                if (token != null) expectations.add(token);
            }
        }
    }

    private Expectation.@Nullable ExpectedToken consumeToken(int lineNumber, int lineOffset) {
        return TestCaseTokenParser.parse(source, lineNumber, lineOffset);
    }

    private Expectation.ExpectedFinding consumeFinding(int lineNumber, int lineOffset) {
        return TestCaseFindingParser.parse(source, lineNumber, lineOffset);
    }

    private String consumeHeader() {
        requireHeaderSeparator();
        var displayName = requireDisplayName().trim();
        requireHeaderSeparator();

        return displayName;
    }

    private String requireDisplayName() {
        String line;
        line = skipEmptyLines();
        if (line.matches(HEADER_SEPARATOR_REGEX)) {
            throw Report.expectDisplayName();
        }
        return line;
    }

    private void requireHeaderSeparator() {
        var line = skipEmptyLines();
        if (!line.matches(HEADER_SEPARATOR_REGEX)) {
            throw Report.expectHeaderSeparator();
        }
    }

    record TestCaseSource(String source, LineIndex lineOffsets) {}

    private TestCaseSource consumeSource() {
        source.tokenStart();

        var startSpan = source.currentSpan();
        var startLine = startSpan.line();
        var startOffset = startSpan.startOffset();

        while (!isAtEnd()) {
            var line = nextLine();
            if (line.matches(TEST_CASE_SEPARATOR_REGEX)) {
                source.tokenReset();
                break;
            }
        }

        var sourceText = source.subSequence(startOffset, source.current());
        var lineOffsets = source.lineOffsets().slice(startLine, source.currentLine() - 1);

        return new TestCaseSource(sourceText.toString(), lineOffsets);
    }

    private String skipEmptyLines() {
        var line = nextLine();
        while (!isAtEnd() && line.isBlank()) {
            line = nextLine();
        }
        return line;
    }

    private String nextLine() {
        source.tokenStart();
        return advanceLine();
    }

    private String advanceLine() {
        while (!isAtEnd() && !source.peek('\n'))
            source.advance();
        // Return the line without trailing newline
        var line = source.lexeme();
        if (!isAtEnd())
            source.advance();
        return line;
    }

    private boolean isAtEnd() {
        return source.isAtEnd();
    }

    private record Errors(Source source) implements ErrorReporter {

        TestInstantiationException expectLineSeparator() {
            return new TestInstantiationException("Unexpected Scanner test case assertions line number!");
        }

        TestInstantiationException expectHeaderSeparator() {
            return error(Advisory.error(MissingSectionHeader)
                    .with(primary("Test header separator (a line of three or more '=' characters) expected here"))
                    .submit());
        }

        TestInstantiationException expectDisplayName() {
            return error(Advisory.error(MissingDisplayName)
                    .with(primary("Test case display name expected here"))
                    .submit());
        }
    }
}
