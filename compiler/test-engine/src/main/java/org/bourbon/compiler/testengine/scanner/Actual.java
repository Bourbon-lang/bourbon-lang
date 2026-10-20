package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Finding;

public sealed interface Actual {
    int startOffset();
    int line();

    static ActualToken of(Token token) {
        return new ActualToken(token);
    }

    static ActualFinding of(Finding diagnostic) {
        return new ActualFinding(diagnostic);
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

    record ActualFinding(Finding finding) implements Actual {
        @Override
        public int startOffset() {
            return finding.requirePrimary().startOffset();
        }

        @Override
        public int line() {
            return finding.requirePrimary().line();
        }
    }
}
