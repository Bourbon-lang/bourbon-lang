package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Diagnostic;

public sealed interface Actual {
    int startOffset();
    int line();

    static ActualToken of(Token token) {
        return new ActualToken(token);
    }

    static ActualDiagnostic of(Diagnostic diagnostic) {
        return new ActualDiagnostic(diagnostic);
    }

    record ActualToken(Token token) implements Actual {
        @Override
        public int startOffset() {
            return token().startOffset();
        }

        @Override
        public int line() {
            return token().line();
        }
    }

    record ActualDiagnostic(Diagnostic diagnostic) implements Actual {
        @Override
        public int startOffset() {
            return Helper.of(diagnostic()).startOffset();
        }

        @Override
        public int line() {
            return Helper.of(diagnostic()).line();
        }
    }
}
