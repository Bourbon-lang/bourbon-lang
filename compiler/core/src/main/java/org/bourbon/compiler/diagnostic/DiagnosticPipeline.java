package org.bourbon.compiler.diagnostic;

import java.util.ArrayList;
import java.util.List;

/// Composable pipeline for reporting compiler diagnostics through an onion of {@link DiagnosticLayer}s.
public final class DiagnosticPipeline {

    private final List<DiagnosticLayer> layers = new ArrayList<>();

    public static DiagnosticPipeline of() {
        return new DiagnosticPipeline();
    }

    public DiagnosticPipeline layer(DiagnosticLayer layer) {
        layers.add(layer);
        return this;
    }

    /// Assembles diagnostic pipeline as diagnostic handler
    public Diagnostic.Handler to(Diagnostic.Handler sink) {
        Diagnostic.Handler current = sink;
        for (var layer  : layers.reversed()) {
            current = layer.apply(current);
        }
        return current;
    }
}