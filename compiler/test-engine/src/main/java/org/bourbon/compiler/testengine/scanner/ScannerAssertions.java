package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Diagnostic;
import org.bourbon.compiler.testengine.scanner.Actual.ActualDiagnostic;
import org.bourbon.compiler.testengine.scanner.Actual.ActualToken;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedDiagnostic;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareDiagnostic;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Missing;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Unexpected;
import org.junit.jupiter.api.NamedExecutable;

import java.util.*;

import static org.junit.jupiter.api.AssertionFailureBuilder.assertionFailure;

public class ScannerAssertions {

    public static List<ScannerAssertion> assertScannerResultsEquals(ScannerTestCase testCase, List<Expectation> expectations, List<Actual> actuals) {
        var executables = new ArrayList<ScannerAssertion>(expectations.size() + actuals.size());
        var it = new Aligner(expectations.listIterator(), actuals.listIterator());
        it.forEachRemaining(executables::addLast);
        return List.copyOf(executables);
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

        private final List<NamedExecutable> executables = new ArrayList<>();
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
                    } else if (expected instanceof ExpectedDiagnostic e
                            && actual instanceof ActualDiagnostic a
                            && diagnosticCodeEquals(e, a)
                            && startOffsetEquals(e, a)) {
                        return new CompareDiagnostic(e, a);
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
                } else if (expected instanceof ExpectedDiagnostic e
                        && actual instanceof ActualDiagnostic a) {
                    return new CompareDiagnostic(e, a);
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
                } else if (expected instanceof ExpectedDiagnostic e &&  actual instanceof ActualDiagnostic a) {
                    if (diagnosticCodeEquals(e, a)) {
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
                } else if (expected instanceof ExpectedDiagnostic e &&  actual instanceof ActualDiagnostic a) {
                    if (diagnosticCodeEquals(e, a)) {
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
                    case ActualDiagnostic(var d) -> Helper.of(d).sourceLocation();
                };
            }

            private String kind() {
                return switch(actual) {
                    case ActualToken _ -> "token";
                    case ActualDiagnostic _ -> "diagnostic";
                };
            }

            private Object payload() {
                return switch (actual) {
                    case ActualToken(var token) -> token;
                    case ActualDiagnostic(var diagnostic) -> diagnostic;
                };
            }
        }

        record Missing(Expectation expectation) implements ScannerAssertion {

            @Override
            public void execute() throws Throwable {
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
                return switch (expectation) {
                    case ExpectedToken(var token, var _) -> token;
                    case ExpectedDiagnostic(var diagnostic, var _) -> diagnostic;
                };
            }

            private String kind() {
                return switch (expectation) {
                    case ExpectedToken _ -> "token";
                    case ExpectedDiagnostic _ -> "diagnostic";
                };
            }

            private String sourceLocation() {
                return switch (expectation) {
                    case ExpectedToken(var t, var _) -> Helper.of(t).sourceLocation();
                    case ExpectedDiagnostic(var d, var _) -> Helper.of(d).sourceLocation();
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

        record CompareDiagnostic(ExpectedDiagnostic expected, ActualDiagnostic actual) implements Compare {
            @Override
            public void execute() {
                assertDiagnosticEquals(expected.diagnostic(), actual.diagnostic());
            }

            @Override
            public String getName() {
                var diagnostic = expected.diagnostic();
                return "Diagnostic \"%s\" at %s".formatted(
                        diagnostic.message(),
                        Helper.of(diagnostic).sourceLocation());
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
                        .formatted(quoted(expected.lexeme()), quoted(actual.lexeme())));
            }
            if (!tokenLiteralEquals(expected, actual)) {
                if (expected.literal() == null) {
                    reason.add("Unexpected literal value <%s> (expected null)"
                            .formatted(actual.literal()));
                } else if (actual.literal() == null) {
                    reason.add("Missing literal value (expected <%s>)"
                            .formatted(expected.literal()));
                } else if (Objects.equals(expected.literal().toString(), actual.literal().toString())) {
                    reason.add("Mismatching literal value: expected: %s<%s>, actual: %s<%s>".formatted(
                            expected.literal().getClass().getSimpleName(), expected.literal(),
                            actual.literal().getClass().getSimpleName(), actual.literal()));
                } else {
                    reason.add("Mismatching literal value: expected: <%s>, actual: <%s>"
                            .formatted(expected.literal(), actual.literal()));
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

    private static void assertDiagnosticEquals(Diagnostic expected, Diagnostic actual) {
        if (!Objects.equals(expected, actual)) {
            var reason = new StringJoiner("; ");
            if (!diagnosticCodeEquals(expected, actual)) {
                var e = expected.code();
                var a = actual.code();
                reason.add("Mismatching diagnostic code: expected: <%s> (%s), actual: <%s> (%s)"
                        .formatted(e.id(), e.title(), a.id(), a.title()));
            }
            if (!diagnosticSeverityEquals(expected, actual)) {
                reason.add("Mismatching severity: expected: <%s>, actual: <%s>"
                        .formatted(expected.severity(), actual.severity()));
            }
            if (!diagnosticMessageEquals(expected, actual)) {
                reason.add("Mismatched diagnostic message: expected: %s, actual: %s"
                        .formatted(quoted(expected.message()), quoted(actual.message())));
            }
            if (!Objects.equals(expected.labels(), actual.labels())) {
                //TODO: Make detailed inventory of which labels are different and how
                reason.add("Mismatching diagnostic labels.");
            }

            assertionFailure()
                    .expected(expected)
                    .actual(actual)
                    .message("Diagnostic %s[%s] with message %s at %s".formatted(
                            expected.severity().name().toLowerCase(Locale.ROOT),
                            expected.code().id(),
                            quoted(expected.message()),
                            Helper.of(expected).sourceLocation()))
                    .reason(reason.toString())
                    .buildAndThrow();
        }
    }

    private static boolean diagnosticMessageEquals(Diagnostic expected, Diagnostic actual) {
        return Objects.equals(expected.message(), actual.message());
    }

    private static boolean diagnosticSeverityEquals(Diagnostic expected, Diagnostic actual) {
        return Objects.equals(expected.severity(), actual.severity());
    }

    private static String quoted(CharSequence lexeme) {
        if (lexeme.isEmpty()) {
            return "\"\"";
        }

        if (lexeme.length() == 1) {
            var c = lexeme.charAt(0);
            return switch (c) {
                case '\'' -> "\"'\"";
                default -> "'" + escape(c) + "'";
            };
        }

        boolean hasDQ = false;
        boolean hasSQ = false;

        int i = 0;
        var s = new StringBuilder();
        while (i < lexeme.length()) {
            char c =  lexeme.charAt(i++);
            hasDQ |= c == '"';
            hasSQ |= c == '\'';
            s.append(escape(c));
        }

        if (hasDQ && hasSQ) {
            return '"' + s.toString().replace("\"", "\\\"") + '"';
        } else if (hasDQ) {
            return "'" + s + "'";
        }

        return '"' + lexeme.toString() + '"';
    }

    private static String escape(char c) {
        return switch (c) {
            case '\0' -> "\\0";
            case '\b' -> "\\b";
            case '\n' -> "\\n";
            case '\r' -> "\\r";
            case '\f' -> "\\f";
            case '\t' -> "\\t";
            default -> String.valueOf(c);
        };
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

    private static boolean diagnosticCodeEquals(ExpectedDiagnostic expected, ActualDiagnostic actual) {
        return diagnosticCodeEquals(expected.diagnostic(), actual.diagnostic());
    }

    private static boolean diagnosticCodeEquals(Diagnostic e, Diagnostic a) {
        return Objects.equals(e.code().id(), a.code().id());
    }

    private static boolean startOffsetEquals(Expectation expected, Actual actual) {
        return expected.startOffset() == actual.startOffset();
    }
}
