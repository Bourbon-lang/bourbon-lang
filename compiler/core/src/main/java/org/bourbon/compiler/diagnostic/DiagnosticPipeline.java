package org.bourbon.compiler.diagnostic;

import java.util.ArrayList;
import java.util.List;

/// Composable pipeline for processing findings from compiler pipeline through an onion of {@link DiagnosticLayer}s.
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
    public Finding.Handler to(Finding.Handler sink) {
        Finding.Handler current = sink;
        for (var layer  : layers.reversed()) {
            current = layer.apply(current);
        }
        return current;
    }
}