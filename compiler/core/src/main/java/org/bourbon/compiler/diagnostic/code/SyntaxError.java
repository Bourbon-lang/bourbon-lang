package org.bourbon.compiler.diagnostic.code;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.SpanName;

/// Error codes related to compiler lexical structure and syntax.
@SuppressWarnings("UnusedReturnValue")
public enum SyntaxError implements DiagnosticCode {

    /// Unexpected character while scanning the source
    UnexpectedCharacter("SYN0001", "Unexpected character"),

    /// Unbalanced multiline comment
    UnbalancedMultilineComment("SYN0002", "Unbalanced multiline comment"),

    /// Failure to parse numeric literal value
    NumericLiteralError("SYN0003", "Failed to parse numeric literal");

    private final String id;
    private final String title;

    SyntaxError(String id, String title) {
        this.id = id;
        this.title = title;
    }

    @Override public String id() {
        return id;
    }

    @Override public String title() {
        return title;
    }


    public static Finding unexpectedCharacter(SourceSpan span) {
        return Finding.of(UnexpectedCharacter)
                .at(span)
                .register();
    }

    public static Finding unbalancedMultilineComment(SourceSpan startSpan, SourceSpan endSpan) {
        return Finding.of(UnbalancedMultilineComment)
                .at(SpanName.start, startSpan)
                .at(SpanName.end, endSpan)
                .register();
    }
}
