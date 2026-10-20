package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Source;
import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.SourceAnnotation;
import org.bourbon.compiler.diagnostic.NumericLiteralError;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedFinding.ExpectedCode;
import org.bourbon.compiler.testengine.scanner.ScannerTestCaseParserError.ErrorReporter;
import org.bourbon.compiler.testengine.scanner.TestCaseFindingParser.FrameEntry.Gutter.Separator;
import org.bourbon.compiler.testengine.scanner.TestCaseFindingParser.FrameEntry.Snippet.Excerpt;
import org.bourbon.compiler.testengine.scanner.TestCaseFindingParser.FrameEntry.Snippet.Label;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.TestInstantiationException;

import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static java.util.stream.Collectors.toMap;

public class TestCaseFindingParser {

    private final Source source;

    private static final Map<String, SpanName> wellKnownSpanNames = Stream.of(
                    SpanName.primary, SpanName.enclosing, SpanName.prefix,
                    SpanName.start, SpanName.end, SpanName.origin, SpanName.target,
                    NumericLiteralError.exponent)
            .collect(toMap(SpanName::name, Function.identity()));

    private final Errors report;

    public TestCaseFindingParser(Source source, int lineNumber, int lineOffset) {
        this.source = source;
        this.report = new Errors(source);
    }

    public static Expectation.ExpectedFinding parse(Source source, int lineNumber, int lineOffset) {
        return new TestCaseFindingParser(source, lineNumber, lineOffset).parseFinding();
    }

    public static boolean isDiagnosticStart(Source source) {
        return source.peek("finding");
    }

    private Expectation.ExpectedFinding parseFinding() {
        var startAt = source.start();
        skipWhitespace();
        consumeFinding();
        var code = consumeCode();
        var message = consumeMessage();
        if (message != null) {
            code = code.withTitle(message);
            Catalog.find(code.id())
                    .filter(diagnosticCode -> !diagnosticCode.title().equals(message))
                    .ifPresent(report::messageDoesNotMatchDiagnosticCodeTitle);
        }
        var finding = Expectation.of(code);
        var headerLength = source.current() - startAt;

        String sourceFileName;
        SpanName primarySpanName = null;

        NumberSource primaryLine;
        NumberSource primaryColumn;

        var spans = new HashMap<SpanName, SourceSpan>();
        var tags = new HashMap<SpanName, String>();
        while (!source.isAtEnd()) {
            advanceWhitespace();
            if (!consumeArrow()) break;

            sourceFileName = consumeSourceFileName();
            requireCharacter(':', () -> "Expecting ':' after source file name");
            primaryLine = consumeInteger("Primary line number");
            requireCharacter(':', () -> "Expecting ':' after primary line number");
            primaryColumn = consumeInteger("Primary column number");

            skipWhitespace();
            requireNewline();

            var frameEntries = new ArrayList<FrameEntry>();
            while (!source.isAtEnd()) {
                var frameEntry = consumeFrameEntry();
                if (frameEntry == null) break;
                frameEntries.add(frameEntry);
            }

            if (!frameEntries.isEmpty()) {
                var it = frameEntries.listIterator();

                Expectation.ExpectedFinding.ExpectedLabel expectedLabel = null;
                while (it.hasNext()) {
                    //noinspection ConstantValue
                    if (it.next() instanceof FrameEntry(var span, var gutter, var snippet)) {
                        switch (snippet) {
                            case Excerpt(var excerptSpan) -> {
                                var lineNumber = gutter.lineNumber().orElseThrow(() -> report.expectInteger(
                                        SourceAnnotation.of(gutter.span(), "Line number expected before source excerpt!"),
                                        SourceAnnotation.of(excerptSpan, "The source excerpt")));

                                if (!it.hasNext()) throw report.expectLabelFragment(
                                        excerptSpan.startOffset() + excerptSpan.length());

                                var labelFragment = it.next();
                                if (labelFragment.snippet() instanceof Label(var labelSpan, var parts)) {
                                    if (labelFragment.gutter().markedPrimary()) {
                                    }
                                }

                                throw report.expectLabelFragment(labelFragment.span());
                            }

                            case Label label -> {
                            }
                            case FrameEntry.Snippet.Tags(var span, var labels) -> {

                            }
                            case FrameEntry.Snippet.Blank _ -> {
                                // Skip this line
                                continue;
                            }
                        }
                    };
                }
            }

            skipBlankLines();
        }

        if (primarySpanName == null) {
            //TODO: Find the most likely primary span candidate and add error marker at missing !
            var headerSpan = source.spanAt(startAt, headerLength);
            throw report.missingPrimarySpan(headerSpan);
        }

        var primary = primarySpanName;
        spans.forEach((name, span) -> {
            if (name != primary) {
                finding.at(name, span);
            }
        });

        var findingSpan = source.spanAt(startAt, source.current() - startAt);
        return finding.build(findingSpan);
    }

    private Map<SpanName, String> parseTags(FrameEntry entry) {
        if (entry.snippet() instanceof FrameEntry.Snippet.Tags(var span, var tags)) {
        }
        return Map.of();
    }


    private NumberSource scanInteger(String numberRole) {
        int start = source.current();
        advanceInteger();
        try {
            int length = source.current() - start;
            var span = source.spanAt(start, length);
            int integer = Integer.parseInt(span.toString());
            return new NumberSource(integer, span);
        } catch (NumberFormatException e) {
            throw report.expectInteger(numberRole);
        }
    }

    private NumberSource consumeInteger(String numberRole) {
        var integer = scanInteger(numberRole);
        source.tokenStart();
        return integer;
    }

    private void advanceInteger() {
        while (!isAtEndOfLine() && Character.isDigit(source.peek()))
            source.advance();
    }

    private String consumeSourceFileName() {
        advanceUntilMatches(':');
        var sourceFileName = source.lexeme();
        if (sourceFileName.isBlank())
            throw report.expectSourceFileName();

        return sourceFileName.trim();
    }

    private boolean consumeArrow() {
        if (source.match("--> ")) {
            skipWhitespace();
            return true;
        }

        source.tokenReset();
        return false;
    }

    record NumberSource(int value, SourceSpan span) {}

    record FrameEntry(SourceSpan span, Gutter gutter, Snippet snippet) {
        record Gutter(
                SourceSpan span,
                Separator separator,
                boolean markedPrimary,
                Optional<NumberSource> lineNumber) {
            enum Separator {
                Source('|'),
                Tags('=');

                final char character;

                Separator(char character) {
                    this.character = character;
                }

                public char c() {
                    return character;
                }

                public static Separator of(char c) {
                    return switch (c) {
                        case '|' -> Source;
                        case '=' -> Tags;
                        default -> throw new IllegalArgumentException("Unknown separator: " + c);
                    };
                }
            }
        }
        sealed interface Snippet {
            SourceSpan span();

            record Blank(SourceSpan span) implements Snippet {}
            record Excerpt(SourceSpan span) implements Snippet {}

            record Label(SourceSpan span, List<Part> parts) implements Snippet {
                sealed interface Part {
                    record Indent(NumberSource source) implements Part {}
                    record Underline(NumberSource source) implements Part {}
                    record SpanName(NumberSource source) implements Part {}
                }
            }
            record Tags(SourceSpan span, List<Tag> tags) implements Snippet {
                record Tag(SourceSpan name, SourceSpan value) {}
            }
        }
    }

    private @Nullable FrameEntry consumeFrameEntry() {
        var gutter = consumeGutter();
        if (gutter != null) {
            var snippet = switch (gutter.separator()) {
                case Source -> consumeSourceSnippet(gutter);
                case Tags -> consumeTagsSnippet(gutter);
            };

            var span = source.currentSpan();
            requireNewline();

            return new FrameEntry(span, gutter, snippet);
        }

        source.tokenReset();
        return null;
    }

    private FrameEntry.@Nullable Gutter consumeGutter() {
        NumberSource lineNumber = null;

        while (!isAtEndOfLine()) {
            char c = source.peek();
            boolean markedPrimary = false;
            switch (c) {
                case ' ' -> source.advance();
                case '!' -> {
                    markedPrimary = true;
                    source.advance();
                }
                case '|', '=' -> {
                    source.advance();
                    var gutter = new FrameEntry.Gutter(
                            source.currentSpan(),
                            Separator.of(c),
                            markedPrimary,
                            Optional.ofNullable(lineNumber));
                    source.tokenStart();
                    return gutter;
                }
                default -> {
                    if (Character.isDigit(c)) {
                        lineNumber = scanInteger("line number");
                    } else {
                        throw report.expectCharacter(' ',
                                "gutter may only contain whitespace, line number or '!' characters");
                    }
                }
            }
        }

        return null;
    }

    private FrameEntry.Snippet consumeSourceSnippet(FrameEntry.Gutter gutter) {
        int start = source.current();
        int beginning = start;

        advanceWhitespace();
        if (isAtEndOfLine()) {
            if (gutter.markedPrimary()) {
                throw report.expectCharacter('^',
                        "Primary label must contain at least one underline character");
            }

            var length = source.current() - start;
            if (gutter.lineNumber().isPresent()) {
                if (length < 1) {
                    throw report.expectCharacter(' ',
                            "Source snippet must have at least one character indentation from gutter");
                }
                return new Excerpt(source.spanAt(start + 1, length - 1));
            }

            return new FrameEntry.Snippet.Blank(source.spanAt(start, length));
        }

        if (gutter.lineNumber().isPresent()) {
            advanceToEndOfLine();
            var length = source.current() - start;
            if (length < 1) {
                throw report.expectCharacter(' ',
                        "Source snippet must have at least one character indentation from gutter");
            }
            return new Excerpt(source.spanAt(start + 1, length - 1));
        }

        int length = source.current() - start;
        if (length < 1) {
            throw report.expectCharacter(' ',
                    "Label snippet must start with at least one character indentation from gutter");
        }

        var parts = new ArrayList<Label.Part>(3);
        parts.add(new Label.Part.Indent(
                new NumberSource(length, source.spanAt(start, length))));

        if (!source.peek("^"))
            throw report.expectCharacter('^',
                    "Expecting one or more underline characters, for the source snippet above");

        start = source.current();
        advanceWhileMatches('^');
        length = start - source.current();
        parts.add(new Label.Part.Underline(
                new NumberSource(length, source.spanAt(start, length))));

        skipWhitespace();
        if (!isAtEndOfLine()) {
            // Optional. In case of multiline span, the span name may be on one of the next lines.
            start = source.current();
            advanceToEndOfLine();
            length = start - source.current();
            parts.add(new Label.Part.SpanName(
                    new NumberSource(length, source.spanAt(start, length))));
        }

        length = source.current() - beginning;
        return new Label(source.spanAt(beginning, length), List.copyOf(parts));
    }

    private FrameEntry.Snippet consumeTagsSnippet(FrameEntry.Gutter gutter) {
        throw new UnsupportedOperationException("Not implemented");
    }

    private String consumeLabelName() {
        advanceToEndOfLine();
        var message = source.lexeme().trim();
        requireNewline();
        return message;
    }

    private NumberSource consumeLabelUnderline() {
        while (!isAtEndOfLine() && source.peek('^')) source.advance();
        var spanLength = source.lexeme().length();
        var span = source.currentSpan();
        skipWhitespace();
        source.tokenStart();
        return new NumberSource(spanLength, span);
    }

    private NumberSource consumeUnderlineIndent() {
        var indent = advanceWhitespace();
        if (indent.isEmpty())
            throw report.expectingSourceLineIndent();
        int columnNumber = source.lexeme().length();
        var span = source.currentSpan();
        source.tokenStart();
        return new NumberSource(columnNumber, span);
    }

    private @Nullable String consumeMessage() {
        if (isAtEndOfLine()) return null;
        requireCharacter(':', () -> "Expecting ':' before spanName");
        skipWhitespace();

        if (isAtEndOfLine())
            throw report.expectDiagnosticCodeTitle();

        advanceToEndOfLine();
        var message = source.lexeme();
        source.tokenStart();

        requireNewline();
        return message;
    }

    private ExpectedCode consumeCode() {
        requireCharacter('[', () -> "Expecting '['");
        while (!source.isAtEnd() && Character.isLetterOrDigit(source.peek())) source.advance();
        var expectedCode = new ExpectedCode(source.currentSpan(), source.lexeme());
        requireCharacter(']', () -> "Expecting ']' after finding id");
        skipWhitespace();
        return expectedCode;
    }

    private void requireCharacter(char c, Supplier<String> message) {
        if (!source.match(c)) {
            throw report.expectCharacter(c, message.get());
        }
        source.tokenStart();
    }

    private void requireNewline() {
        if (!source.isAtEnd() && !source.match('\n')) {
            throw report.expectCharacter('\n', "Expecting newline");
        }
        source.tokenStart();
    }

    private void consumeFinding() {
        if (source.match("finding")) {
            skipWhitespace();
            return;
        }

        throw report.expectFinding();
    }

    private void skipWhitespace() {
        advanceWhitespace();
        source.tokenStart();
    }

    private String advanceWhitespace() {
        while (!isAtEndOfLine() && Character.isWhitespace(source.peek())) source.advance();
        return source.lexeme();
    }

    private void skipBlankLines() {
        while (!source.isAtEnd()) {
            advanceWhitespace();
            if (!isAtEndOfLine()) {
                source.tokenReset();
                return;
            }
            requireNewline();
        }
    }

    @SuppressWarnings("SameParameterValue")
    private void advanceWhileMatches(char c) {
        while (!isAtEndOfLine() && source.peek(c)) source.advance();
    }

    @SuppressWarnings("SameParameterValue")
    private void advanceUntilMatches(char end) {
        while (!isAtEndOfLine() && !source.peek(end)) source.advance();
    }

    private void advanceToEndOfLine() {
        while (!isAtEndOfLine()) source.advance();
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    private boolean isAtEndOfLine() {
        return source.isAtEnd() || source.peek('\n');
    }

    @SuppressWarnings("SameParameterValue")
    public record Errors(Source source) implements ErrorReporter {

        TestInstantiationException expectCharacter(char c, String message) {
            return error(Advisory.error(TestCaseFindingParserError.CharacterExpected, message)
                    .with(primary(switch (c) {
                        case '\n' -> "An end of line should be here";
                        case '\'' -> "The \"'\" is expected here";
                        default -> "The '" + c + "' character is expected here";
                    })));
        }

        TestInstantiationException expectFinding() {
            return error(Advisory.error(TestCaseFindingParserError.NotAFinding)
                    .with(primary("Expected 'finding' here")));
        }

        void messageDoesNotMatchDiagnosticCodeTitle(DiagnosticCode code) {
            Advisory.warning(TestCaseFindingParserError.MessageDoesNotMatchCodeTitle)
                    .with(primary("Should have said \"%s\"".formatted(code.title())));
        }

        TestInstantiationException expectDiagnosticCodeTitle() {
            return error(Advisory.warning(TestCaseFindingParserError.MissingDiagnosticCodeTitle)
                    .with(primary("Missing finding id title")));
        }


        TestInstantiationException expectSourceFileName() {
            return error(Advisory.error(TestCaseFindingParserError.MissingSourceFileName)
                    .with(primary("Source file name expected.")));
        }

        public TestInstantiationException expectLabelFragment(int startOffset) {
            return expectLabelFragment(source.spanAt(startOffset, 1));
        }

        public TestInstantiationException expectLabelFragment(SourceSpan span) {
            return error(Advisory.error(TestCaseFindingParserError.MissingLabelFragment)
                    .with(primary("Label fragment expected")));
        }

        TestInstantiationException expectInteger(String numberRole) {
            return error(Advisory.error(ScannerTestCaseParserError.NumericValueExpected)
                    .with(primary("%s expected".formatted(numberRole))));
        }

        TestInstantiationException expectInteger(SourceSpan span, String numberRole) {
            return error(Advisory.error(ScannerTestCaseParserError.NumericValueExpected)
                    .with(SourceAnnotation.of(span, "%s expected".formatted(numberRole))));
        }

        TestInstantiationException expectInteger(SourceAnnotation primary, SourceAnnotation ... rest) {
            var advisory = Advisory.error(ScannerTestCaseParserError.NumericValueExpected).with(primary);
            if (rest.length > 0) {
                Arrays.stream(rest).forEach(advisory::with);
            }
            return error(advisory);
        }

        TestInstantiationException expectingSourceLineIndent() {
            return error(Advisory.error(TestCaseFindingParserError.MissingColumnOffset)
                    .with(primary("Source line ident should be at least one character wide!")));
        }

        TestInstantiationException moreThanOnePrimarySpan(int sourceOffset) {
            return error(Advisory.error(TestCaseFindingParserError.MultiplePrimarySpans)
                    .with(at(sourceOffset, "Second primary span is not allowed")));
        }

        TestInstantiationException primarySpanLocationMismatch(int line, NumberSource actualLine, int column,
                                                               NumberSource actualColumn) {
            var annotations = new ArrayList<SourceAnnotation>();
            if (line != actualLine.value()) {
                annotations.addLast(SourceAnnotation.of(actualLine.span(),
                        "Expected %d as primary label line number".formatted(line)));
            }
            if (column != actualColumn.value()) {
                annotations.addLast(SourceAnnotation.of(actualColumn.span(),
                        "Expected %d as primary column number".formatted(column)));
            }

            var it = annotations.listIterator();
            var advisory = Advisory.error(TestCaseFindingParserError.PrimarySourceLocationMismatch).with(it.next());
            while (it.hasNext()) advisory.with(it.next());

            return error(advisory);
        }

        TestInstantiationException missingPrimarySpan(SourceSpan headerSpan) {
            return error(Advisory.error(TestCaseFindingParserError.MissingPrimarySpan)
                    .with(SourceAnnotation.of(headerSpan, "Mark at least one finding span as primary!")));
        }

        private SourceAnnotation at(int sourceOffset, String message) {
            return SourceAnnotation.of(source.spanAt(sourceOffset, 1), message);
        }
    }
}
