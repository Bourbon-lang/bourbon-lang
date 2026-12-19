package org.bourbon.compiler.advisory;

import org.bourbon.compiler.SourceSpan;

public record SourceAnnotation(SourceSpan span, String message) {
    public static SourceAnnotation of(SourceSpan span, String message) {
        return new SourceAnnotation(span, message);
    }


    public int line() {
        return span.line();
    }

    public int column() {
        return span.column();
    }

    public String sourceName() {
        return span.name().name();
    }
}
