package org.bourbon.compiler.diagnostic.code;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.TagMap.Tag;

public enum CompilerBug implements DiagnosticCode {
    CompilerBug("INT0000", "Compiler bug");

    private final String id;
    private final String title;

    CompilerBug(String id, String title) {
        this.id = id;
        this.title = title;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String title() {
        return title;
    }

    /// A reason for a compiler bug
    public enum Reason {
        /// Feature is not yet implemented
        NotImplemented,

        /// Unexpected compiler exception
        UnexpectedError,

        /// Compiler
        UnregisteredDiagnosticCode,
    }

    public static final Tag<Reason> reason = Tag.of("reason", Reason.class);
    public static final Tag<DiagnosticCode> unregisteredDiagnosticCode = Tag.of("unregisteredDiagnosticCode", DiagnosticCode.class);


    @SuppressWarnings("unused")
    public static Finding notImplemented(SourceSpan sourceSpan, String message) {
        return Finding.of(CompilerBug)
                .at(sourceSpan)
                .tag(reason, Reason.NotImplemented)
                .tag(Tag.message, message)
                .register();
    }

    @SuppressWarnings("UnusedReturnValue")
    public static Finding unexpectedCompilerError(SourceSpan sourceSpan, String message) {
        return Finding.of(CompilerBug)
                .at(sourceSpan)
                .tag(reason, Reason.UnexpectedError)
                .tag(Tag.message, message)
                .register();
    }

    public static Finding unexpectedCompilerError(SourceSpan sourceSpan, String message, Throwable cause) {
        return Finding.of(CompilerBug)
                .at(sourceSpan)
                .tag(reason, Reason.UnexpectedError)
                .tag(Tag.cause, cause)
                .tag(Tag.message, message)
                .register();
    }
}
