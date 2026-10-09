package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Label;
import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Diagnostic;

import java.util.Comparator;
import java.util.Optional;

public class Helper {

    private Helper() {
        throw new UnsupportedOperationException("Do not instantiate");
    }

    public static DiagnosticHelper of(Diagnostic diagnostic) {
        return new DiagnosticHelper(diagnostic);
    }

    public static TokenHelper of(Token token) {
        return new TokenHelper(token);
    }

    public record DiagnosticHelper(Diagnostic diagnostic) {
        public int startOffset() {
            return primaryLabel()
                    .or(this::widestLabel)
                    .map(DiagnosticHelper::startOffset)
                    .orElse(0);
        }

        private Optional<Label> widestLabel() {
            return diagnostic.labels().stream().min(Comparator
                    .<Label>comparingInt(DiagnosticHelper::startOffset)
                    .thenComparingInt(DiagnosticHelper::length));
        }

        private Optional<Label> primaryLabel() {
            return diagnostic.labels().stream().filter(Label::isPrimary).findFirst();
        }

        private static int startOffset(Label l) {
            return l.span().startOffset();
        }

        private static int length(Label l) {
            return l.span().length();
        }

        public String sourceLocation() {
            return primaryLabel()
                    .or(this::widestLabel)
                    .map(Label::span)
                    .map(s -> s.line() + ":" + s.column())
                    .orElseThrow(() -> new IllegalArgumentException("Diagnostic without any labels"));
        }

        public int line() {
            return primaryLabel()
                    .or(this::widestLabel)
                    .map(Label::span)
                    .map(SourceSpan::line)
                    .orElseThrow(() -> new IllegalArgumentException("Diagnostic without any labels"));
        }

        public int column() {
            return primaryLabel()
                    .or(this::widestLabel)
                    .map(Label::span)
                    .map(SourceSpan::column)
                    .orElseThrow(() -> new IllegalArgumentException("Diagnostic without any labels"));
        }
    }

    public record TokenHelper(Token token) {
        public int startOffset() {
            return token.startOffset();
        }

        public String sourceLocation() {
            return token.line() + ":" + token.column();
        }
    }
}
