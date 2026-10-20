package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Scanner;
import org.bourbon.compiler.Source;
import org.bourbon.compiler.Sources;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.AdvisoryConsole;
import org.bourbon.compiler.advisory.AdvisoryLayout;
import org.bourbon.compiler.advisory.AsciiAdvisoryConsole;
import org.bourbon.compiler.consultant.Consultant;
import org.bourbon.compiler.diagnostic.CompilerPhase;
import org.bourbon.compiler.diagnostic.DiagnosticLayer;
import org.bourbon.compiler.diagnostic.DiagnosticPipeline;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.effects.io.PrintWriter;
import org.bourbon.compiler.effects.io.Stderr;
import org.bourbon.compiler.effects.io.Stdout;
import org.bourbon.compiler.testengine.BourbonContext;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedFinding;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareFinding;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Missing;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Unexpected;
import org.bourbon.compiler.util.Exceptions;
import org.junit.platform.commons.JUnitException;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.*;
import org.junit.platform.engine.support.hierarchical.Node;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class ScannerTestCaseDescriptor extends AbstractTestDescriptor implements Node<BourbonContext> {

    public ScannerTestCaseDescriptor(UniqueId uniqueId, TestSource source) {
        super(uniqueId, asDisplayName(source), source);
    }

    @Override
    public Type getType() {
        return Type.CONTAINER_AND_TEST;
    }

    @Override
    public ExecutionMode getExecutionMode() {
        return ExecutionMode.SAME_THREAD;
    }

    @Override
    public SkipResult shouldBeSkipped(BourbonContext context) {
        if (isDisabled()) {
            return SkipResult.skip("Test case has been disabled with .disabled file extension");
        }
        return SkipResult.doNotSkip();
    }

    @Override
    public void around(BourbonContext context, Invocation<BourbonContext> invocation) {
        var stdoutBytes = new ByteArrayOutputStream();
        var stderrBytes = new ByteArrayOutputStream();
        var stdoutStream = new PrintStream(stdoutBytes, true, StandardCharsets.UTF_8);
        var stderrStream = new PrintStream(stderrBytes, true, StandardCharsets.UTF_8);

        try {
            Effects.handle(() -> sneakyInvoke(context, invocation))
                    .with(Catalog.Handler.class, context.buildCatalog())
                    .with(Stdout.Handler.class, Stdout.of(stdoutStream))
                    .with(Stderr.Handler.class, Stderr.of(stderrStream))
                    .with(PrintWriter.Handler.class, Stderr.of(stderrStream))
                    .with(Advisory.Handler.class, new AdvisoryLayout())
                    .with(Sources.Handler.class, context.sources())
                    .with(AdvisoryConsole.Handler.class, new AsciiAdvisoryConsole())
                    .call();
        } finally {
            context.publishOutput(this, stdoutBytes, stderrBytes);
        }
    }

    private void sneakyInvoke(BourbonContext context, Invocation<BourbonContext> invocation) {
        try {
            invocation.invoke(context);
        } catch (Exception e) {
            throw Exceptions.sneakyThrow(e);
        }
    }

    @Override
    public BourbonContext execute(BourbonContext context, DynamicTestExecutor dynamicTestExecutor) throws Exception {
        var generateAssertions = context.configuration().generateAssertions();
        var testSource = requireTestSource();
        var testCase = parseTestCase(testSource, generateAssertions);
        var actuals = scanInput(testCase.input());

        if (generateAssertions) {
            generateTestCase(testSource, testCase, actuals);
            return context;
        }

        var assertions = createAssertions(testSource, testCase, actuals);
        for (var assertion : assertions) {
            addChild(assertion);
            dynamicTestExecutor.execute(assertion);
        }
        dynamicTestExecutor.awaitFinished();
        return context;
    }

    private void generateTestCase(TestSource testSource, ScannerTestCase testCase, List<Actual> actuals) {
        var displayName = testCase.displayName().trim();
        var input = (CharSequence) testCase.input();
        writeTestSource(testSource, out -> {
            var separator = "=".repeat(displayName.length());
            out.println(separator);
            out.println(displayName);
            out.println(separator);

            out.print(input); // This already includes newline

            out.println("---");
            var assertions = TestCaseAssertionGenerator.generateAssertions(actuals);
            out.println(assertions);
        });
    }

    private static ScannerTestCase parseTestCase(TestSource testSource, boolean skipExpectations) {
        var source = loadTestSource(testSource);
        var parser = new ScannerTestCaseParser(source, skipExpectations);
        return Effects.handle(parser::parseTestCase)
                .with(Sources.Handler.class, Sources.of(source))
                .get();
    }

    private static List<Actual> scanInput(Source input) {
        var actualDiagnostics = new ArrayList<Finding>();
        List<Token> actualTokens;
        try (var consultant = new Consultant()) {
            Sources.put(input);
            actualTokens = Effects.handle(() -> Scanner.scanTokens(input))
                    .with(Finding.Handler.class, DiagnosticPipeline.of()
                            .layer(DiagnosticLayer.validating())
                            .layer(DiagnosticLayer.teeing(consultant))
                            .to(actualDiagnostics::addLast))
                    .get();
            consultant.report(CompilerPhase.ScannerFinished.on(input));
        }
        return mergeActuals(actualTokens, actualDiagnostics);
    }

    private List<ScannerAssertionDescriptor> createAssertions(TestSource testSource, ScannerTestCase testCase, List<Actual> actuals) {
        var index = new AtomicInteger(0);
        var parentId = getUniqueId();

        return ScannerAssertions.assertScannerResultsEquals(testCase, testCase.expectations(), actuals).stream()
                .map(assertion -> new ScannerAssertionDescriptor(
                        parentId.append("assertion", String.valueOf(index.getAndIncrement())),
                        assertion.getName(),
                        withPosition(testSource, assertion),
                        assertion
                ))
                .toList();
    }

    private TestSource requireTestSource() {
        return getSource().orElseThrow(() -> new JUnitException("No test source provided for " + getUniqueId()));
    }

    private static Source loadTestSource(TestSource testSource) {
        try {
            return switch (testSource) {
                case FileSource f -> {
                    try (var stream = new FileInputStream(f.getFile())) {
                        yield Source.named(f.getFile().getName()).of(Source.Content.read(stream));
                    }
                }
                case ClasspathResourceSource cp -> {
                    var name = cp.getClasspathResourceName();
                    try (var stream = Thread.currentThread().getContextClassLoader().getResourceAsStream(name)) {
                        if (stream == null) {
                            throw new JUnitException("Classpath resource not found: " + name);
                        }
                        yield Source.named(name).of(Source.Content.read(stream));
                    }
                }
                case UriSource u -> Source.of(u.getUri());
                default -> throw new JUnitException("Unexpected test source: " + testSource);
            };
        } catch (IOException e) {
            throw Exceptions.sneakyThrow(e);
        }
    }

    private void writeTestSource(TestSource testSource, Consumer<java.io.PrintWriter> output) {
        try {
            switch (testSource) {
                case FileSource f -> {
                    var file = f.getFile();
                    try (var out = new FileOutputStream(file);
                         var writer = new java.io.PrintWriter(out)) {
                        output.accept(writer);
                    }
                }
                default -> throw new JUnitException("Cannot generate tests for source: " + testSource);
            }
        } catch (IOException e) {
            throw Exceptions.sneakyThrow(e);
        }
    }

    private static List<Actual> mergeActuals(List<Token> actualTokens, List<Finding> actualDiagnostics) {
        var ti = actualTokens.listIterator();
        var fi = actualDiagnostics.listIterator();

        var actuals = new ArrayList<Actual>(actualTokens.size() + actualDiagnostics.size());
        while (ti.hasNext() && fi.hasNext()) {
            var token = Actual.of(ti.next());
            var finding = Actual.of(fi.next());
            if (token.startOffset() < finding.startOffset()) {
                actuals.addLast(token);
                fi.previous();
            } else if (finding.startOffset() < token.startOffset()) {
                actuals.addLast(finding);
                ti.previous();
            } else {
                actuals.addLast(token);
                actuals.addLast(finding);
            }
        }

        ti.forEachRemaining(t -> actuals.addLast(Actual.of(t)));
        fi.forEachRemaining(f -> actuals.addLast(Actual.of(f)));
        return actuals;
    }

    private static TestSource withPosition(TestSource testSource, ScannerAssertion assertion) {
        return switch (testSource) {
            case FileSource file -> file.withPosition(positionOf(assertion));
            default -> testSource;
        };
    }

    private static FilePosition positionOf(ScannerAssertion assertion) {
        return switch (assertion) {
            case CompareToken(var expected, var _) -> positionOf(expected);
            case CompareFinding(var expected, var _) -> positionOf(expected);
            case Missing(var expected) -> positionOf(expected);
            case Unexpected(var actual) -> positionOf(actual);
        };
    }

    private static FilePosition positionOf(Expectation expectation) {
        return switch (expectation) {
            case ExpectedFinding(var span, var _) -> FilePosition.from(span.line(), span.column());
            case ExpectedToken(var span, var _) -> FilePosition.from(span.line(), span.column());
        };
    }

    private static FilePosition positionOf(Actual actual) {
        return switch (actual) {
            case Actual.ActualToken(var token) -> FilePosition.from(token.line() + 3, token.column());
            case Actual.ActualFinding(var finding) -> {
                var f = Helper.of(finding);
                yield FilePosition.from(f.line() + 3, f.column());
            }
        };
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
        var endIndex = sourceName.indexOf('.', startIndex);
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
}
