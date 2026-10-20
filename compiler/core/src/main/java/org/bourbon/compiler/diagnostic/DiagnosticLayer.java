package org.bourbon.compiler.diagnostic;

import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.diagnostic.code.CompilerBug;

import java.util.Objects;
import java.util.function.UnaryOperator;

/// A composable interception layer in the diagnostic reporting pipeline.
///
/// Layers wrap a downstream {@link Finding.Handler}, allowing diagnostics
/// to be intercepted, validated, transformed, or suppressed.
@FunctionalInterface
public interface DiagnosticLayer {
    static DiagnosticLayer filtering() {
        return transforming(finding -> finding);
    }

    Finding.Handler apply(Finding.Handler next);

    /// Diagnostic handler layer checking if the diagnostic code has been registered with the diagnostic catalog.
    static DiagnosticLayer validating() {
        return transforming(finding -> {
            if (!Catalog.contains(finding.code())) {
                var originalCode = finding.code();
                var primarySpan = finding.requirePrimary();

                // Report unregistered diagnostic code as a finding here
                Finding.of(CompilerBug.CompilerBug)
                        .at(primarySpan)
                        .tag(CompilerBug.reason, CompilerBug.Reason.UnregisteredDiagnosticCode)
                        .tag(CompilerBug.unregisteredDiagnosticCode, originalCode)
                        .register();
            }
            return finding;
        });
    }

    /// Diagnostic layer that transforms the incoming diagnostic before passing it on to another layer in the handler chain.
    static DiagnosticLayer transforming(UnaryOperator<Finding> transform) {
        Objects.requireNonNull(transform);
        return next -> finding -> next.report(transform.apply(finding));
    }

    /// Returns a diagnostic layer that reports given diagnostic to the provided handler and then forwards it to the
    /// next layer in the chain.
    static DiagnosticLayer teeing(Finding.Handler handler) {
        return next -> finding -> {
            handler.report(finding);
            next.report(finding);
        };
    }
}
