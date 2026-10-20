package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Finding;

public sealed interface Helper permits Helper.FindingHelper, Helper.ExpectedFindingHelper, Helper.TokenHelper {

    SourceSpan sourceSpan();

    default int line() {
        return sourceSpan().line();
    }

    default int column() {
        return sourceSpan().column();
    }

    default String sourceLocation() {
        return line() + ":" + column();
    }

    static Helper of(Finding finding) {
        return new FindingHelper(finding);
    }

    static Helper of(Expectation.ExpectedFinding finding) {
        return new ExpectedFindingHelper(finding);
    }

    static Helper of(Token token) {
        return new TokenHelper(token);
    }

    record FindingHelper(Finding finding) implements Helper {
        @Override
        public SourceSpan sourceSpan() {
            return finding.requirePrimary();
        }
    }

    record ExpectedFindingHelper(Expectation.ExpectedFinding finding) implements Helper {
        @Override
        public SourceSpan sourceSpan() {
            return finding.inputLocation();
        }
    }

    record TokenHelper(Token token) implements Helper {
        @Override
        public SourceSpan sourceSpan() {
            throw new UnsupportedOperationException("Token does not have source span");
        }

        @Override
        public int line() {
            return token.line();
        }

        @Override
        public int column() {
            return token.column();
        }
    }
}
