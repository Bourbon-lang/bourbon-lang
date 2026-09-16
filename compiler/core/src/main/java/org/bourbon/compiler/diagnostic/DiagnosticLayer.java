package org.bourbon.compiler.diagnostic;

import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.diagnostic.code.InternalErrorCode;

import java.util.Locale;
import java.util.Objects;
import java.util.function.UnaryOperator;

/// A composable interception layer in the diagnostic reporting pipeline.
///
/// Layers wrap a downstream {@link Diagnostic.Handler}, allowing diagnostics
/// to be intercepted, validated, transformed, or suppressed.
@FunctionalInterface
public interface DiagnosticLayer {
    Diagnostic.Handler apply(Diagnostic.Handler next);

    /// Diagnostic layer that transforms the incoming diagnostic before passing it on to another layer in the handler chain.
    static DiagnosticLayer transforming(UnaryOperator<Diagnostic> transform) {
        Objects.requireNonNull(transform);
        return next -> diagnostic -> next.report(transform.apply(diagnostic));
    }

    /// Diagnostic handler layer checking if the diagnostic code has been registered with the diagnostic catalog.
    static DiagnosticLayer validating() {
        return transforming(diagnostic -> {
            if (!Catalog.contains(diagnostic.code())) {
                var originalSeverity = diagnostic.severity().name().toLowerCase(Locale.ROOT);
                var originalCode = diagnostic.code().id();
                return new Diagnostic(
                        InternalErrorCode.CompilerBug,
                        Diagnostic.Severity.ERROR,
                        "Compiler Bug: Unregistered diagnostic code %s[%s]. Original message: %s"
                                .formatted(originalSeverity, originalCode, diagnostic.message()),
                        diagnostic.labels());
            }
            return diagnostic;
        });
    }

    /// Returns a diagnostic layer that reports given diagnostic to the provided handler and then forwards it to the
    /// next layer in the chain.
    static DiagnosticLayer teeing(Diagnostic.Handler handler) {
        return next -> diagnostic -> {
            handler.report(diagnostic);
            next.report(diagnostic);
        };
    }
}
