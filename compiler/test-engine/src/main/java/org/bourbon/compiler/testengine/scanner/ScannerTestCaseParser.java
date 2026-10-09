package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.*;
import org.bourbon.compiler.diagnostic.Diagnostic;
import org.bourbon.compiler.testengine.TestCaseError;
import org.bourbon.compiler.testengine.TestInitiationErrors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.TestInstantiationException;

import java.util.ArrayList;
import java.util.List;

public class ScannerTestCaseParser {

    public static final String HEADER_SEPARATOR_REGEX = "^={3,}$";
    public static final String TEST_CASE_SEPARATOR_REGEX = "^-{3,}$";

    private final Source source;

    private final List<Expectation.ExpectedToken> expectedTokens = new ArrayList<>();
    private final List<Expectation.ExpectedDiagnostic> expectedDiagnostics = new ArrayList<>();

    private final ScannerParserReporter Report;

    public ScannerTestCaseParser(Source source) {
        this.source = source;
        this.Report = new ScannerParserReporter(source);
    }

    @FunctionalInterface
    public interface SourceLineIndex {
        int lineOffsetAt(String sourceName, int lineNumber);
    }

    public ScannerTestCase parseTestCase() {
        var displayName = consumeHeader();

        var source = consumeSource();
        var testCaseInput = source.source();
        var lineOffsets = source.lineOffsets();

        if (!isAtEnd()) {
            consumeExpectations(lineOffsets);
        }

        var namedSource = Source.named(this.source.name()).of(testCaseInput);
        return new ScannerTestCase(displayName, namedSource, expectations(source));
    }

    private List<Expectation> expectations(TestCaseSource source) {
        // Add EOF token to the end of token list
        if (expectedTokens.isEmpty()
                || !expectedTokens.getLast().hasType(TokenType.EOF)) {

            var lineOffsets = source.lineOffsets();
            int lineNumber = lineOffsets.lines();

            var eof = new Token(TokenType.EOF, "", null, lineNumber, 1, source.source().length(), 0);
            expectedTokens.add(Expectation.of(eof).at(this.source.spanAt(this.source.length(), 0)));
        }

        expectedTokens.sort(Expectation.sourceOrder());
        expectedDiagnostics.sort(Expectation.sourceOrder());

        return mergeExpectations();
    }

    private ArrayList<Expectation> mergeExpectations() {
        var it =  expectedTokens.listIterator();
        var id = expectedDiagnostics.listIterator();

        var expectations = new ArrayList<Expectation>(expectedTokens.size() + expectedDiagnostics.size());
        while (it.hasNext() && id.hasNext()) {
            var token = it.next();
            var diagnostic = id.next();
            if (token.startOffset() < diagnostic.startOffset()) {
                expectations.add(token);
                id.previous();
            } else if (diagnostic.startOffset() < token.startOffset()) {
                expectations.add(diagnostic);
                it.previous();
            } else {
                expectations.add(token);
                expectations.add(diagnostic);
            }
        }

        it.forEachRemaining(expectations::add);
        id.forEachRemaining(expectations::add);

        return expectations;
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

            // Reset scanner position to start of the line
            source.tokenReset();
            if (TestCaseDiagnosticParser.isDiagnosticStart(source)) {
                expectedDiagnostics.add(consumeDiagnostic(lineNumber, (_, number) -> lineIndex.lineOffset(number)));
            } else {
                var token = consumeToken(lineNumber, lineOffset);
                if (token != null)
                    expectedTokens.add(token);
            }
        }
    }

    private Expectation.@Nullable ExpectedToken consumeToken(int lineNumber, int lineOffset) {
        return TestCaseTokenParser.parse(source, lineNumber, lineOffset);
    }

    private Expectation.ExpectedDiagnostic consumeDiagnostic(int lineNumber, SourceLineIndex sourceLineIndex) {
        return TestCaseDiagnosticParser.parse(source, lineNumber, sourceLineIndex);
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

    private record ScannerParserReporter(Source source) {
        private TestInstantiationException error(Diagnostic diagnostic) {
            return TestInitiationErrors.toException(diagnostic);
        }

        private TestInstantiationException error(String message, Label label) {
            return error(Diagnostic.error(TestCaseError.TestCaseParserError, message, List.of(label)));
        }

        TestInstantiationException expectLineSeparator() {
            return error("Failed to parse test case specification " + source.name(),
                    Label.primaryOf(source.currentSpan(), "Expected at least one line separator: \"---\""));
        }

        TestInstantiationException expectHeaderSeparator() {
            return error("Failed to parse test case specification " + source.name(),
                    Label.primaryOf(source.currentSpan(), "Expected test header separator (a line of three or more '=' characters)"));
        }

        TestInstantiationException expectDisplayName() {
            return error("Failed to parse test case specification " + source.name(),
                    Label.primaryOf(source.currentSpan(), "Expected test case display name"));
        }
    }
}
