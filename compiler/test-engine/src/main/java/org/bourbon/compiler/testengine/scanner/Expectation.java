package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.TokenType;
import org.bourbon.compiler.diagnostic.Diagnostic;

import java.util.Arrays;
import java.util.Comparator;

public sealed interface Expectation permits Expectation.ExpectedToken, Expectation.ExpectedDiagnostic {
    int startOffset();
    int line();

    SourceSpan span();

    static ExpectedTokenOnly of(Token token) {
        return new ExpectedTokenOnly(token);
    }

    static ExpectedDiagnosticOnly of(Diagnostic diagnostic) {
        return new ExpectedDiagnosticOnly(diagnostic);
    }

    static Comparator<Expectation> sourceOrder() {
        return Comparator.comparingInt(Expectation::startOffset)
                .thenComparingInt(e -> Arrays.asList(Expectation.class.getPermittedSubclasses()).indexOf(e.getClass()));
    };

    record ExpectedTokenOnly(Token token) {
        public ExpectedToken at(SourceSpan span) {
            return new ExpectedToken(token, span);
        }
    }
    record ExpectedToken(Token token, SourceSpan span) implements Expectation {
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


    record ExpectedDiagnosticOnly(Diagnostic diagnostic) {
        public ExpectedDiagnostic at(SourceSpan span) {
            return new ExpectedDiagnostic(diagnostic, span);
        }
    }

    record ExpectedDiagnostic(Diagnostic diagnostic, SourceSpan span) implements Expectation {
        public int startOffset() {
            return Helper.of(diagnostic).startOffset();
        }

        public int line() {
            return Helper.of(diagnostic).line();
        }
    }
}
