package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Scanner;
import org.bourbon.compiler.Source;
import org.bourbon.compiler.Sources;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.AdvisoryConsole;
import org.bourbon.compiler.advisory.AdvisoryLayout;
import org.bourbon.compiler.advisory.AsciiAdvisoryConsole;
import org.bourbon.compiler.diagnostic.Consultant;
import org.bourbon.compiler.diagnostic.Diagnostic;
import org.bourbon.compiler.diagnostic.DiagnosticLayer;
import org.bourbon.compiler.diagnostic.DiagnosticPipeline;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.effects.io.Stdout;
import org.bourbon.compiler.testengine.BourbonEngineExecutionContext;
import org.bourbon.compiler.util.Exceptions;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.TestInstantiationException;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor;
import org.junit.platform.engine.support.descriptor.ClasspathResourceSource;
import org.junit.platform.engine.support.descriptor.FileSource;
import org.junit.platform.engine.support.descriptor.UriSource;
import org.junit.platform.engine.support.hierarchical.Node;

import java.io.IOException;
import java.util.ArrayList;

public class ScannerTestCaseDescriptor extends AbstractTestDescriptor implements Node<BourbonEngineExecutionContext> {

    private @Nullable ScannerTestCase testCase = null;

    public ScannerTestCaseDescriptor(UniqueId uniqueId, TestSource source) {
        super(uniqueId, asDisplayName(source), source);
    }

    @Override public Type getType() {
        return Type.TEST;
    }

    @Override public SkipResult shouldBeSkipped(BourbonEngineExecutionContext context) {
        if (isDisabled()) {
            return SkipResult.skip("Test case has been disabled with .disabled filename extension");
        }
        return SkipResult.doNotSkip();
    }

    @Override
    public BourbonEngineExecutionContext prepare(BourbonEngineExecutionContext context) {
        var listener = context.executionRequest().getEngineExecutionListener();
        var reportEntry = context.run(this::compileTestCase);
        listener.reportingEntryPublished(this, reportEntry);
        return context;
    }

    @Override public BourbonEngineExecutionContext execute(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) {
        var listener = context.executionRequest().getEngineExecutionListener();
        var reportEntry = context.run(() -> executeTestCase(context, dynamicTestExecutor));
        listener.reportingEntryPublished(this, reportEntry);
        return context;
    }

    private void compileTestCase() {
        getSource().map(PrepareExecutor::new).ifPresent(PrepareExecutor::compileTestCase);
    }

    private void executeTestCase(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) {
        var testCase = requireTestCase();

        var source = testCase.input();
        var actualDiagnostics = new ArrayList<Diagnostic>();
        var actualTokens = Effects.handle(() -> Scanner.scanTokens(source))
                .with(Diagnostic.Handler.class, DiagnosticPipeline.of()
                        .layer(DiagnosticLayer.validating())
                        .layer(DiagnosticLayer.teeing(new Consultant()))
                        .to(actualDiagnostics::add))
                .with(Sources.Handler.class, Sources.of(source))
                .with(Advisory.Handler.class, new AdvisoryLayout())
                .with(AdvisoryConsole.Handler.class, new AsciiAdvisoryConsole())
                .get();

        actualTokens.forEach(token -> Stdout.println(token.toString()));
    }

    private void storeTestCase(ScannerTestCase testCase) {
        ScannerTestCaseDescriptor.this.testCase = testCase;
    }

    private ScannerTestCase requireTestCase() {
        if (testCase == null) {
            throw new IllegalStateException("Test case has not been compiled yet!");
        }

        return testCase;
    }

    private static Source loadTestSource(TestSource testSource) {
        try {
            return switch (testSource) {
                case FileSource f -> Source.of(f.getFile());
                case UriSource u -> Source.of(u.getUri());
                default -> throw new IllegalStateException("Unexpected test source " + testSource);
            };
        } catch (IOException e) {
            throw Exceptions.sneakyThrow(e);
        }
    }

    public boolean isDisabled() {
        return getSource()
                .map(ScannerTestCaseDescriptor::getSourceName)
                .filter(s -> s.endsWith(".disabled"))
                .isPresent();
    }

    private static String asDisplayName(TestSource source) {
        var sourceName = getSourceName(source);
        var startIndex = sourceName.lastIndexOf('/') + 1;
        var endIndex = sourceName.indexOf('.',  startIndex);
        return sourceName.substring(startIndex, endIndex < 0 ? sourceName.length() : endIndex);
    }

    private static String getSourceName(TestSource source) {
        return switch (source) {
            case ClasspathResourceSource cp -> cp.getClasspathResourceName();
            case FileSource f -> f.getFile().toString();
            case UriSource u -> u.getUri().getPath();
            default -> throw new IllegalArgumentException("Unrecognized test source " + source);
        };
    }

    private class PrepareExecutor {
        private final TestSource testSource;

        private PrepareExecutor(TestSource testSource) {
            this.testSource = testSource;
        }

        private void compileTestCase() {
            try {
                var source = loadTestSource(testSource);
                var sources = Sources.of(source);
                var parser = new ScannerTestCaseParser(source);
                storeTestCase(Effects.handle(parser::parseTestCase)
                        .with(Diagnostic.Handler.class, DiagnosticPipeline.of()
                                .layer(DiagnosticLayer.validating())
                                .to(new Consultant()))
                        .with(Advisory.Handler.class, new AdvisoryLayout())
                        .with(Sources.Handler.class, sources)
                        .with(AdvisoryConsole.Handler.class, new AsciiAdvisoryConsole())
                        .get());
            } catch (Throwable t) {
                throw new TestInstantiationException("Failed to compile the test case", t);
            }
        }


    }

}
