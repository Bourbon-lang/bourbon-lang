package org.bourbon.compiler.diagnostic;

import org.bourbon.compiler.Source;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;

public enum CompilerPhase implements DiagnosticCode {
    ScannerFinished;

    @Override
    public String id() {
        return "PHASE%04d".formatted(ordinal() + 1);
    }

    @Override
    public String title() {
        return name();
    }

    public Finding on(Source source) {
        return Finding.of(this).at(source.currentSpan()).build();
    }
}
