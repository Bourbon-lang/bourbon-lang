package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.Sources;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.TokenType;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.testengine.utils.CharSequences;
import org.jspecify.annotations.Nullable;

import java.util.*;

;

public sealed interface Expectation permits Expectation.ExpectedToken, Expectation.ExpectedFinding {
    int startOffset();
    int line();

    SourceSpan span();

    static ExpectedTokenOnly of(Token token) {
        return new ExpectedTokenOnly(token);
    }

    static ExpectedFindingBuilder of(ExpectedFinding.ExpectedCode code) {
        return new ExpectedFindingBuilder(code);
    }

    record ExpectedTokenOnly(Token token) {
        public ExpectedToken at(SourceSpan span) {
            return new ExpectedToken(span, token);
        }
    }
    record ExpectedToken(SourceSpan span, Token token) implements Expectation {
        public int startOffset() {
            return token.startOffset();
        }

        public int line() {
            return token.line();
        }

        public boolean hasType(TokenType tokenType) {
            return token.type() == tokenType;
        }
    }

    record ExpectedFinding(
            SourceSpan span,
            SourceSpan inputLocation,
            ExpectedCode code,
            List<ExpectedLabel> labels,
            List<ExpectedTag> tags) implements Expectation {

        @Override
        public int startOffset() {
            return inputLocation().startOffset();
        }

        @Override
        public int line() {
            return inputLocation().line();
        }

        public int column() {
            return inputLocation().column();
        }

        public List<ExpectationMismatch> diff(Finding finding) {
            var mismatches = new ArrayList<ExpectationMismatch>();
            var actualId = finding.code().id();
            var expectedId = this.code().id();
            if (!CharSequences.equals(expectedId, actualId)) {
                mismatches.add(new ExpectationMismatch("code",
                        "Finding code does not match",
                        this.code().span(),
                        expectedId,
                        actualId));
            }


            var labels = new ArrayList<>(labels());
            var spans = new HashMap<>(finding.spans());
            var actualPrimarySpanName = finding.primarySpanName();

            var iterator = labels().listIterator();
            while (iterator.hasNext()) {
                var label = iterator.next();
                if (label.markedAsPrimary()) {
                    if (CharSequences.equals(actualPrimarySpanName.name(), label.name().name())) {
                        var spanName = SpanName.of(label.name().name());
                        mismatches.addAll(label.diff(spanName, finding.requirePrimary()));

                        spans.remove(spanName);
                        iterator.remove();
                        break;
                    }
                }
            }

            for (var label : labels) {
                var spanName = SpanName.of(label.name().name());
                var span = spans.remove(spanName);

                if (span == null) {
                    var propertySpec = ExpectedLabel.spanNamePrefix(spanName);
                    mismatches.add(new ExpectationMismatch(propertySpec,
                            "Missing finding label!",
                            label.span(),
                            label.asSourceSpan(),
                            null));
                } else {
                    mismatches.addAll(label.diff(spanName, finding.requirePrimary()));
                }
            }
            return List.copyOf(mismatches);
        }

        public record ExpectedCode(SourceSpan span, String id, String title) implements DiagnosticCode {
            public ExpectedCode(SourceSpan span, String id) {
                this(span, id, "Diagnostic code " + id);
            }
            public ExpectedCode withTitle(String title) {
                return new ExpectedCode(span, id, title);
            }
        }

        public record ExpectedLabel(SourceSpan span, ExpectedFilename file, ExpectedLabelLine line, ExpectedLabelColumn column, ExpectedUnderline underline, ExpectedLabelName name) {
            public boolean markedAsPrimary() {
                return false;
            }

            public List<ExpectationMismatch> diff(SpanName spanName, SourceSpan sourceSpan) {
                var mismatches = new ArrayList<ExpectationMismatch>();

                var expectedSourceName = file().name();
                var actualSourceName = sourceSpan.name().name();
                var prefix = spanNamePrefix(spanName);
                if (!CharSequences.equals(expectedSourceName, actualSourceName)) {
                    mismatches.add(new ExpectationMismatch(prefix + ".source",
                            "Mismatched finding's span source file name!",
                            file().span(),
                            expectedSourceName.toString(),
                            actualSourceName));
                }

                if (line().number() != sourceSpan.line()) {
                    mismatches.add(new ExpectationMismatch(
                            prefix + ".line",
                            "Mismatched finding's span line number!",
                            line().span(),
                            line().number(),
                            sourceSpan.line()));
                }

                if (column().number != sourceSpan.column()) {
                    mismatches.add(new ExpectationMismatch(prefix + ".column",
                            "Mismatched finding's span column number!",
                            column().span(),
                            column().number(),
                            sourceSpan.column()));
                }
                if (underline().length() != sourceSpan.length()) {
                    mismatches.add(new ExpectationMismatch(
                            prefix + ".length",
                            "Mismatched finding's span length!",
                            underline().span(),
                            underline().length(),
                            sourceSpan.length()));
                }

                return mismatches.isEmpty() ? List.of() : List.copyOf(mismatches);
            }

            private static String spanNamePrefix(SpanName spanName) {
                return "span[" + spanName.name() + "]";
            }

            public SourceSpan asSourceSpan() {
                var sourceFileName = file().name().toString();
                var source = Objects.requireNonNull(Sources.get(sourceFileName), "Source not found: " + sourceFileName);

                var line = line().number();
                var column = column().number();

                var startOffset = source.lineOffsets().offsetOf(line, column);
                return source.spanAt(startOffset, underline().length());
            }
        }

        public record ExpectedFilename(SourceSpan span, CharSequence name) {}

        public record ExpectedLabelName(SourceSpan span, CharSequence name) {}

        public record ExpectedLabelLine(SourceSpan span, int number) {}
        public record ExpectedLabelColumn(SourceSpan span, int number) {}
        public record ExpectedUnderline(SourceSpan span, int length) {}

        public record ExpectedTag(SourceSpan span, CharSequence name) {}
    }

    record ExpectationMismatch(
            String pathSpec,
            String message,
            SourceSpan span,
            @Nullable Object expected,
            @Nullable Object actual) {}


    final class ExpectedFindingBuilder {
        private final ExpectedFinding.ExpectedCode code;
        private final List<ExpectedFinding.ExpectedLabel> labels = new ArrayList<>();
        private final List<ExpectedFinding.ExpectedTag> tags = new ArrayList<>();
        private @Nullable SourceSpan inputLocation = null;

        private ExpectedFindingBuilder(ExpectedFinding.ExpectedCode code) {this.code = code;}

        public ExpectedFindingBuilder with(ExpectedLabelBuilder label) {
            var newLabel = label.build();
            if (newLabel.markedAsPrimary()) {
                this.inputLocation = newLabel.asSourceSpan();
            }
            labels.add(newLabel);
            return this;
        }

        public ExpectedFindingBuilder with(ExpectedFinding.ExpectedTag tag) {
            tags.add(tag);
            return this;
        }

        public ExpectedFinding build(SourceSpan span) {
            if (inputLocation == null) {
                inputLocation = findPrimaryLabel()
                        .or(labels.stream()::findFirst)
                        .map(ExpectedFinding.ExpectedLabel::asSourceSpan)
                        .orElseThrow(() -> new IllegalStateException("FIXME: Throw proper test case parser error"));
            }
            return new ExpectedFinding(span, inputLocation, code, labels, tags);
        }

        private Optional<ExpectedFinding.ExpectedLabel> findPrimaryLabel() {
            return labels.stream()
                    .filter(ExpectedFinding.ExpectedLabel::markedAsPrimary)
                    .min(labelComparator());
        }

        private Comparator<ExpectedFinding.ExpectedLabel> labelComparator() {
            return Comparator
                    .comparing((ExpectedFinding.ExpectedLabel l) -> l.line().number())
                    .thenComparing((ExpectedFinding.ExpectedLabel l) -> l.column().number());
        }
    }

    final class ExpectedLabelBuilder {

        private ExpectedLabelBuilder() {

        }

        public ExpectedFinding.ExpectedLabel build() {
            return new ExpectedFinding.ExpectedLabel(FIXME);
        }
    }
}
