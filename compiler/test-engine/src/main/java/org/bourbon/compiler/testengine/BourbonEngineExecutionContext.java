package org.bourbon.compiler.testengine;

import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.effects.io.Stderr;
import org.bourbon.compiler.effects.io.Stdout;
import org.junit.platform.engine.ExecutionRequest;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.engine.support.hierarchical.EngineExecutionContext;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public record BourbonEngineExecutionContext(ExecutionRequest executionRequest) implements EngineExecutionContext {
    public ReportEntry run(Runnable task) {

        var stdoutBytes = new ByteArrayOutputStream();
        var stderrBytes = new ByteArrayOutputStream();

        var stdoutStream = new PrintStream(stdoutBytes, true, StandardCharsets.UTF_8);
        var stderrStream = new PrintStream(stderrBytes, true, StandardCharsets.UTF_8);

        var reportEntries = new HashMap<String, String>();
        try {
            Effects.handle(task)
                    .with(Catalog.Handler.class, Catalog.builder()
                            .add(DiagnosticCode::standardErrorCodes)
                            .add(TestCaseError.class)
                            .build())
                    .with(Stdout.Handler.class, Stdout.of(stdoutStream))
                    .with(Stderr.Handler.class, Stderr.of(stderrStream))
                    .call();
        } finally {
            if (stdoutBytes.size() > 0) {
                reportEntries.put("stdout", stdoutBytes.toString(StandardCharsets.UTF_8));
            }

            if (stderrBytes.size() > 0) {
                reportEntries.put("stderr", stderrBytes.toString(StandardCharsets.UTF_8));
            }
        }

        return ReportEntry.from(Map.copyOf(reportEntries));
    }
}
