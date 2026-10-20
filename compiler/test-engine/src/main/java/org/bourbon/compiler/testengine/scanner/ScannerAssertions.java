package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Sources;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.testengine.scanner.Actual.ActualFinding;
import org.bourbon.compiler.testengine.scanner.Actual.ActualToken;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedFinding;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareFinding;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Missing;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Unexpected;
import org.bourbon.compiler.testengine.utils.CharSequences;
import org.bourbon.compiler.util.Strings;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AssertionFailureBuilder;
import org.junit.jupiter.api.NamedExecutable;
import org.opentest4j.MultipleFailuresError;

import java.util.*;

import static java.util.stream.Collectors.joining;
import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

public class ScannerAssertions {

    public static List<ScannerAssertion> assertScannerResultsEquals(ScannerTestCase testCase, List<Expectation> expectations, List<Actual> actuals) {
        debugExpectedVsActuals(testCase.input().length(), expectations, actuals);
        var executables = new ArrayList<ScannerAssertion>(expectations.size() + actuals.size());
        var it = new Aligner(expectations.listIterator(), actuals.listIterator());
        it.forEachRemaining(executables::addLast);
        return List.copyOf(executables);
    }

    private static void debugExpectedVsActuals(int length, List<Expectation> expectations, List<Actual> actuals) {
        var expectedVsActuals = new @Nullable String[length + 1][2];

        expectations.forEach(e -> System.out.println(e.startOffset() + " (of " + length + "): " + toString(e)));

        expectations.forEach(e -> expectedVsActuals[e.startOffset()][0] = toString(e));
        actuals.forEach(a -> expectedVsActuals[a.startOffset()][1] = toString(a));

        int maxExpectedWidth = 0;
        int maxActualWifth = 0;
        for (var i = 0; i < length; i++) {
            var expected = expectedVsActuals[i][0];
            var actual = expectedVsActuals[i][1];
            if (expected == null && actual == null) continue;

            maxExpectedWidth = Math.max(maxExpectedWidth, expected == null ? 0 : expected.length());
            maxActualWifth = Math.max(maxActualWifth, actual == null ? 0 : actual.length());
        }

        System.out.println("╓" + "─".repeat(maxExpectedWidth + maxActualWifth + 7) + "╖");
        for (var i = 0; i < length; i++) {
            var expected = expectedVsActuals[i][0];
            var actual = expectedVsActuals[i][1];
            if (expected == null && actual == null) continue;

            if (expected == null) expected = " ".repeat(maxExpectedWidth);
            if (expected.length() < maxExpectedWidth)
                expected = " ".repeat(maxExpectedWidth - expected.length()) + expected;

            if (actual == null) actual = " ".repeat(maxActualWifth);
            if (actual.length() < maxActualWifth)
                actual += " ".repeat(maxActualWifth - actual.length());

            System.out.printf("║ %s <=> %s ║%n", expected, actual);
        }
        System.out.println("╙" + "─".repeat(2 * maxExpectedWidth + 7) + "╜");
    }

    private static String toString(Actual a) {
        return switch (a) {
            case ActualToken(var token) -> toString(token);
            case ActualFinding(var finding) -> toString(finding);
        };
    }

    private static String toString(Expectation e) {
        return switch (e) {
            case ExpectedToken(_, var token) -> toString(token);
            case ExpectedFinding f -> toString(f);
        };
    }

    private static String toString(ExpectedFinding finding) {
        return formatFinding(finding.code().id(), finding.line(), finding.column());
    }

    private static String toString(Finding finding) {
        return formatFinding(finding.code().id(), finding.requirePrimary().line(), finding.requirePrimary().column());
    }

    private static String formatFinding(CharSequence code, int line, int column) {
        return "[%s] %d:%d".formatted(code, line, column);
    }

    private static String toString(Token token) {
        return token.type() + " " + token.line() + ":" + token.column();
    }

    /// Iterator over lists (iterators) of expectations and actual values
    /// that returns scanner assertion executables.
    ///
    /// It tries to detect perfectly aligned expectations to actual results of
    /// the scanner scanning output to compose a list of test assertions.
    /// This will attempt to detect insertions and omissions from list on either
    /// side so that the resulting assertions would only detect items that do not
    /// match expectations. Otherwise, an inserted or missing item will cascade into
    /// a list of mismatches, caused by a shift in items in one of the lists.
    private static final class Aligner implements Iterator<ScannerAssertion> {
        private final int LOOKAHEAD_WINDOW = 4;

        private final ListIterator<Expectation> expectations;
        private final ListIterator<Actual> actuals;

        private int expectationLookaheadSteps = 0;
        private int actualLookaheadSteps = 0;

        private Aligner(ListIterator<Expectation> expectations, ListIterator<Actual> actuals) {
            this.expectations = expectations;
            this.actuals = actuals;
        }


        @Override
        public boolean hasNext() {
            return expectations.hasNext() || actuals.hasNext();
        }

        @Override
        public ScannerAssertion next() {
            if (hasNext()) {
                if (expectationLookaheadSteps == 0 && actualLookaheadSteps == 0) {
                    if (!expectations.hasNext())
                        return new Unexpected(actuals.next());

                    if (!actuals.hasNext())
                        return new Missing(expectations.next());

                    var expected = expectations.next();
                    var actual = actuals.next();

                    // 1. Direct match: same kind on same line + primary classifier (+ secondary identifier)
                    if (expected instanceof ExpectedToken e
                            && actual instanceof ActualToken a
                            && tokenTypeEquals(e, a)
                            && tokenLexemeEquals(e, a)
                            && startOffsetEquals(expected, actual)) {
                        return new CompareToken(e, a);
                    } else if (expected instanceof ExpectedFinding e
                            && actual instanceof ActualFinding a
                            && findingCodeEquals(e, a)
                            && startOffsetEquals(e, a)) {
                        return new CompareFinding(e, a);
                    }

                    // 2. Mismatch: calculate lookahead and rewind both iterators
                    expectationLookaheadSteps = expectationLookahead(actual);
                    actualLookaheadSteps = actualLookahead(expected);

                    expectations.previous();
                    actuals.previous();
                }

                // 3. If both found a match ahead, keep the closer one (ties go to actuals)
                if (expectationLookaheadSteps > 0 && actualLookaheadSteps > 0) {
                    if (actualLookaheadSteps <= expectationLookaheadSteps)
                        expectationLookaheadSteps = 0;
                    else
                        actualLookaheadSteps = 0;
                }

                // 4. Drain active lookahead counter
                if (actualLookaheadSteps > 0) {
                    actualLookaheadSteps--;
                    return new Unexpected(actuals.next());
                } else if (expectationLookaheadSteps > 0) {
                    expectationLookaheadSteps--;
                    return new Missing(expectations.next());
                }

                // 5. Both counters are 0 (neither lookahead found a match)
                var expected = expectations.next();
                var actual = actuals.next();

                if (expected instanceof ExpectedToken e
                        && actual instanceof ActualToken a) {
                    return new CompareToken(e, a);
                } else if (expected instanceof ExpectedFinding e
                        && actual instanceof ActualFinding a) {
                    return new CompareFinding(e, a);
                } else if (expected.startOffset() < actual.startOffset()) {
                    actuals.previous();
                    return new Missing(expected);
                } else {
                    expectations.previous();
                    return new Unexpected(actual);
                }
            }

            throw new NoSuchElementException();
        }

        private int actualLookahead(Expectation expected) {
            var anchor = actuals.previousIndex();
            var steps = 0;

            while (actuals.hasNext()) {
                var actual = actuals.next();

                // Break after reaching the lookahead window
                int window = actuals.previousIndex() - anchor;
                if (window > LOOKAHEAD_WINDOW) break;
                if (expected.line() < actual.line()) break;

                if (expected instanceof ExpectedToken e && actual instanceof ActualToken a) {
                    if (tokenTypeEquals(e, a) && tokenLexemeEquals(e, a)) {
                        steps = window;
                        break;
                    }
                } else if (expected instanceof ExpectedFinding e &&  actual instanceof ActualFinding a) {
                    if (findingCodeEquals(e, a)) {
                        steps = window;
                        break;
                    }
                }
            }

            // Rewind iterator
            while (anchor < actuals.previousIndex()) actuals.previous();
            return steps;
        }

        private int expectationLookahead(Actual actual) {
            var anchor = expectations.previousIndex();
            var steps = 0;

            while (expectations.hasNext()) {
                var expected = expectations.next();

                // Break after reaching the lookahead window
                int window = expectations.previousIndex() - anchor;
                if (window > LOOKAHEAD_WINDOW) break;
                if (actual.line() < expected.line()) break;

                if (expected instanceof ExpectedToken e && actual instanceof ActualToken a) {
                    if (tokenTypeEquals(e, a) && tokenLexemeEquals(e, a)) {
                        steps = window;
                        break;
                    }
                } else if (expected instanceof ExpectedFinding e &&  actual instanceof ActualFinding a) {
                    if (findingCodeEquals(e, a)) {
                        steps = window;
                        break;
                    }
                }
            }

            // Rewind iterator
            while (anchor < expectations.previousIndex()) expectations.previous();
            return steps;
        }

    }

    public sealed interface ScannerAssertion extends NamedExecutable {
        record Unexpected(Actual actual) implements ScannerAssertion {
            @Override
            public void execute() {
                var payload = payload();
                assertionFailure()
                        .actual(payload)
                        .message(getName())
                        .buildAndThrow();
            }

            @Override
            public String getName() {
                return "Unexpected %s at %s".formatted(kind(), sourceLocation());
            }

            private String sourceLocation() {
                return switch (actual) {
                    case ActualToken(var t) -> Helper.of(t).sourceLocation();
                    case ActualFinding(var f) -> Helper.of(f).sourceLocation();
                };
            }

            private String kind() {
                return switch(actual) {
                    case ActualToken _ -> "token";
                    case ActualFinding _ -> "finding";
                };
            }

            private Object payload() {
                return switch (actual) {
                    case ActualToken(var token) -> new TestCaseTokenGenerator()
                            .add(token)
                            .generate()
                            .collect(joining("\n"));

                    case ActualFinding(var finding) -> new TestCaseFindingGenerator()
                            .apply(finding);
                };
            }
        }

        record Missing(Expectation expectation) implements ScannerAssertion {

            @Override
            public void execute() {
                assertionFailure()
                        .expected(payload())
                        .message(getName())
                        .buildAndThrow();
            }

            @Override
            public String getName() {
                return "Missing %s at %s".formatted(kind(), sourceLocation());
            }

            private Object payload() {
                var span = expectation().span();
                var sourceName = span.name().name();
                return Sources.require(sourceName).subSequence(span).toString();
            }

            private String kind() {
                return switch (expectation) {
                    case ExpectedToken _ -> "token";
                    case ExpectedFinding _ -> "finding";
                };
            }

            private String sourceLocation() {
                return switch (expectation) {
                    case ExpectedToken(var _, var t) -> Helper.of(t).sourceLocation();
                    case ExpectedFinding f -> Helper.of(f).sourceLocation();
                };
            }
        }

        sealed interface Compare extends ScannerAssertion {}

        record CompareToken(ExpectedToken expected, ActualToken actual) implements Compare {
            @Override
            public void execute() {
                assertTokenEquals(expected.token(), actual.token());
            }

            @Override
            public String getName() {
                var token = expected.token();
                return "Token %s (lexeme: %s) at %s".formatted(
                        token.type().name(),
                        token.lexeme(),
                        Helper.of(token).sourceLocation());
            }
        }

        record CompareFinding(ExpectedFinding expected, ActualFinding actual) implements Compare {
            @Override
            public void execute() {
                assertFindingEquals(expected, actual.finding());
            }

            @Override
            public String getName() {
                var expected = expected();
                return "Finding \"%s\" at %d:%d".formatted(
                        expected.code().id(), expected.line(), expected.column());
            }
        }
    }

    private static void assertTokenEquals(Token expected, Token actual) {
        if (!Objects.equals(expected, actual)) {
            var reason = new StringJoiner("; ");
            if (!tokenTypeEquals(expected, actual)) {
                reason.add("Actual token type is %s".formatted(actual.type().name()));
            }
            if (!tokenLexemeEquals(expected, actual)) {
                reason.add("Mismatching lexeme: expected: %s, actual: %s"
                        .formatted(Strings.quoted(expected.lexeme()), Strings.quoted(actual.lexeme())));
            }
            if (!tokenLiteralEquals(expected, actual)) {
                if (expected.literal() == null) {
                    reason.add("Unexpected literal value <%s> (expected null)"
                            .formatted(actual.literal()));
                } else if (actual.literal() == null) {
                    reason.add("Missing literal value (expected <%s>)"
                            .formatted(Strings.quoted(expected.literal())));
                } else if (Objects.equals(expected.literal().toString(), actual.literal().toString())) {
                    reason.add("Mismatching literal value: expected: %s<%s>, actual: %s<%s>".formatted(
                            expected.literal().getClass().getSimpleName(), expected.literal(),
                            actual.literal().getClass().getSimpleName(), actual.literal()));
                } else {
                    reason.add("Mismatching literal value: expected: <%s>, actual: <%s>"
                            .formatted(Strings.quoted(expected.literal()), Strings.quoted(actual.literal())));
                }
            }

            assertionFailure()
                    .expected(expected)
                    .actual(actual)
                    .message("Token %s at %s".formatted(
                            expected.type(),
                            Helper.of(expected).sourceLocation()))
                    .reason(reason.toString())
                    .buildAndThrow();
        }
    }

    private static void assertFindingEquals(ExpectedFinding expected, Finding actual) {
        var diff = expected.diff(actual);
        if (!diff.isEmpty()) {
            if (diff.size() == 1) {
                var reason = diff.getFirst();
                AssertionFailureBuilder.assertionFailure()
                        .message(reason.message())
                        .reason(reason.pathSpec())
                        .expected(reason.expected())
                        .actual(reason.actual())
                        .buildAndThrow();
            } else {
                var failures = diff.stream()
                        .map(mismatch -> assertionFailure()
                                .expected(mismatch.expected())
                                .actual(mismatch.actual())
                                .reason(mismatch.pathSpec()))
                        .map(AssertionFailureBuilder::build)
                        .toList();
                throw new MultipleFailuresError(
                        "Mismatched finding [%s] at %d:%d".formatted(
                                expected.code().id(),
                                expected.line(), expected.column()),
                        failures);
            }
        }
    }

    private static boolean primarySpanNameEquals(Finding expected, Finding actual) {
        return Objects.equals(expected.primarySpanName(), actual.primarySpanName());
    }

    private static boolean tokenLexemeEquals(ExpectedToken expected, ActualToken actual) {
        return tokenLexemeEquals(expected.token(), actual.token());
    }

    private static boolean tokenLexemeEquals(Token e, Token a) {
        return e.lexeme().equals(a.lexeme());
    }

    private static boolean tokenTypeEquals(ExpectedToken expected, ActualToken actual) {
        return tokenTypeEquals(expected.token(), actual.token());
    }

    private static boolean tokenTypeEquals(Token expected, Token actual) {
        return expected.type() == actual.type();
    }

    private static boolean tokenLiteralEquals(Token expected, Token actual) {
        return Objects.equals(expected.literal(), actual.literal());
    }

    private static boolean findingCodeEquals(ExpectedFinding expected, ActualFinding actual) {
        return findingCodeEquals(expected.code(), actual.finding().code());
    }

    private static boolean findingCodeEquals(ExpectedFinding.ExpectedCode expected, DiagnosticCode actual) {
        return CharSequences.equals(expected.id(), actual.id());
    }

    private static boolean startOffsetEquals(Expectation expected, Actual actual) {
        return expected.startOffset() == actual.startOffset();
    }
}
