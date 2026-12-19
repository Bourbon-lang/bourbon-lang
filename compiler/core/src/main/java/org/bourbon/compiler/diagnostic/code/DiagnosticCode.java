package org.bourbon.compiler.diagnostic.code;

import org.bourbon.compiler.diagnostic.CompilerPhase;

import java.util.Objects;
import java.util.stream.Stream;

/// Unique identifier and title for a recognized compiler diagnostic code.
///
/// Implementations are typically domain-specific enums (such as {@link SyntaxError}
/// or {@link IOError}) conforming to the standard 4-digit taxonomy.
public interface DiagnosticCode {
    String id();
    String title();

    static Stream<DiagnosticCode> compilerErrorCodes() {
        return Stream.of(CompilerPhase.class, CompilerBug.class, IOError.class, SyntaxError.class)
                .flatMap(e -> Stream.of(e.getEnumConstants()));
    }

    static boolean equals(DiagnosticCode a, DiagnosticCode b) {
        return Objects.equals(a.id(), b.id());
    }
}
