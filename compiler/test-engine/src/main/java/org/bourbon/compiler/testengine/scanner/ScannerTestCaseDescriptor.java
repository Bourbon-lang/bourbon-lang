package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.*;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.AdvisoryConsole;
import org.bourbon.compiler.advisory.AdvisoryLayout;
import org.bourbon.compiler.advisory.AsciiAdvisoryConsole;
import org.bourbon.compiler.diagnostic.Consultant;
import org.bourbon.compiler.diagnostic.Diagnostic;
import org.bourbon.compiler.diagnostic.DiagnosticLayer;
import org.bourbon.compiler.diagnostic.DiagnosticPipeline;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.testengine.BourbonEngineExecutionContext;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedDiagnostic;
import org.bourbon.compiler.testengine.scanner.Expectation.ExpectedToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareDiagnostic;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.CompareToken;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Missing;
import org.bourbon.compiler.testengine.scanner.ScannerAssertions.ScannerAssertion.Unexpected;
import org.bourbon.compiler.util.Exceptions;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.extension.TestInstantiationException;
import org.junit.platform.engine.EngineExecutionListener;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.*;
import org.junit.platform.engine.support.hierarchical.Node;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class ScannerTestCaseDescriptor extends AbstractTestDescriptor implements Node<BourbonEngineExecutionContext> {

    private @Nullable ScannerTestCase testCase = null;

    public ScannerTestCaseDescriptor(UniqueId uniqueId, TestSource source) {
        super(uniqueId, asDisplayName(source), source);
    }

    @Override public Type getType() {
        return Type.CONTAINER_AND_TEST;
    }

    @Override public SkipResult shouldBeSkipped(BourbonEngineExecutionContext context) {
        if (isDisabled()) {
            return SkipResult.skip("Test case has been disabled with .disabled filename extension");
        }
        return SkipResult.doNotSkip();
    }

    @Override
    public BourbonEngineExecutionContext prepare(BourbonEngineExecutionContext context) {
        if (!isDisabled()) {
            var listener = context.executionRequest().getEngineExecutionListener();
            var reportEntry = context.run(this::compileTestCase);
            listener.reportingEntryPublished(this, reportEntry);
        }
        return context;
    }

    @Override public BourbonEngineExecutionContext execute(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) {
        var listener = context.executionRequest().getEngineExecutionListener();
        var reportEntry = context.run(() -> executeTestCase(context, dynamicTestExecutor));
        listener.reportingEntryPublished(this, reportEntry);
        return context;
    }

    private void compileTestCase() {
        getSource().ifPresent(this::compileTestCase);
    }

    private void compileTestCase(TestSource testSource) {
        try {
            var source = loadTestSource(testSource);
            var sources = Sources.of(source);
            var parser = new ScannerTestCaseParser(source);
            var testCase = Effects.handle(parser::parseTestCase)
                    .with(Diagnostic.Handler.class, DiagnosticPipeline.of()
                            .layer(DiagnosticLayer.validating())
                            .to(new Consultant()))
                    .with(Advisory.Handler.class, new AdvisoryLayout())
                    .with(Sources.Handler.class, sources)
                    .with(AdvisoryConsole.Handler.class, new AsciiAdvisoryConsole())
                    .get();

            storeTestCase(testCase);
        } catch (Throwable t) {
            throw new TestInstantiationException("Failed to compile the test case", t);
        }
    }

    private void executeTestCase(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) {
        try {
            tryExecuteTestCase(context, dynamicTestExecutor);
        } catch (InterruptedException e) {
            throw Exceptions.sneakyThrow(e);
        }
    }

    private void tryExecuteTestCase(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) throws InterruptedException {
        new ScannerTestCaseExecutor(context, dynamicTestExecutor).executeTestCase();
    }

    class ScannerTestCaseExecutor {
        private final DynamicTestExecutor dynamicTestExecutor;
        private final EngineExecutionListener listener;
        private final ScannerTestCase testCase;
        private final TestSource testSource;

        ScannerTestCaseExecutor(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) {
            this.dynamicTestExecutor = dynamicTestExecutor;
            this.listener = context.executionRequest().getEngineExecutionListener();
            this.testCase = requireTestCase();
            this.testSource = requireTestSource();
        }

        public void executeTestCase() throws InterruptedException {
            var source = testCase.input();
            var actualDiagnostics = new ArrayList<Diagnostic>();
            var actualTokens = scanTokens(source, actualDiagnostics);

            var actuals = mergeActuals(actualTokens, actualDiagnostics);
            var assertions = createAssertions(actuals);

            assertions.forEach(this::execute);
            dynamicTestExecutor.awaitFinished();
        }

        private static List<Token> scanTokens(Source source, ArrayList<Diagnostic> actualDiagnostics) {
            return Effects.handle(() -> Scanner.scanTokens(source))
                    .with(Diagnostic.Handler.class, DiagnosticPipeline.of()
                            .layer(DiagnosticLayer.validating())
                            .layer(DiagnosticLayer.teeing(new Consultant()))
                            .to(actualDiagnostics::add))
                    .with(Sources.Handler.class, Sources.of(source))
                    .with(Advisory.Handler.class, new AdvisoryLayout())
                    .with(AdvisoryConsole.Handler.class, new AsciiAdvisoryConsole())
                    .get();
        }

        private void execute(ScannerAssertionDescriptor descriptor) {
            dynamicTestExecutor.execute(descriptor, listener);
        }

        private List<ScannerAssertionDescriptor> createAssertions(List<Actual> actuals) {
            var expectations = testCase.expectations();
            var index = new AtomicInteger(0);
            var parentId = getUniqueId();

            return ScannerAssertions.assertScannerResultsEquals(testCase, expectations, actuals).stream()
                    .map(executable -> {
                        int n = index.getAndIncrement();
                        return new ScannerAssertionDescriptor(
                                parentId.append("assertion", String.valueOf(n)),
                                executable.getName(),
                                withPosition(executable),
                                executable
                        );
                    })
                    .peek(this::addChild)
                    .toList();
        }

        private void addChild(ScannerAssertionDescriptor descriptor) {
            ScannerTestCaseDescriptor.this.addChild(descriptor);
        }

        private TestSource withPosition(ScannerAssertion executable) {
            return switch (testSource) {
                case FileSource file -> withPosition(file, executable);
                default -> testSource;
            };
        }

        private TestSource withPosition(FileSource fileSource, ScannerAssertion executable) {
            return switch (executable) {
                case CompareToken(var expected, var _) -> fileSource.withPosition(filePostionOf(expected));
                case CompareDiagnostic(var expected, var _) -> fileSource.withPosition(filePostionOf(expected));
                case Missing(var expected) -> fileSource.withPosition(filePostionOf(expected));
                case Unexpected(var actual) -> fileSource.withPosition(filePositionOf(actual));
            };
        }

        private FilePosition filePositionOf(Actual actual) {
            return switch (actual) {
                case Actual.ActualToken(var token) -> filePositionOf(token);
                case Actual.ActualDiagnostic(var diagnostic) -> filePositionOf(diagnostic);
            };
        }

        private FilePosition filePostionOf(Expectation expectation) {
            return switch (expectation) {
                case ExpectedDiagnostic(var _, var span) -> filePositionOf(span);
                case ExpectedToken(var _, var span) -> filePositionOf(span);
            };
        }

        private static FilePosition filePositionOf(SourceSpan span) {
            return FilePosition.from(span.line(), span.column());
        }

        private static FilePosition filePositionOf(Token unexpectedToken) {
            return FilePosition.from(unexpectedToken.line() + 3, unexpectedToken.column());
        }
        private static FilePosition filePositionOf(Diagnostic unexpectedDiagnostic) {
            var diagnostic = Helper.of(unexpectedDiagnostic);
            return FilePosition.from(diagnostic.line() + 3, diagnostic.column());
        }
    }

    private TestSource requireTestSource() {
        return getSource().orElseThrow(() -> new TestInstantiationException("No test source provided"));
    }

    private List<Actual> mergeActuals(List<Token> actualTokens, ArrayList<Diagnostic> actualDiagnostics) {
        var it =  actualTokens.listIterator();
        var id = actualDiagnostics.listIterator();

        var actuals = new ArrayList<Actual>(actualTokens.size() + actualDiagnostics.size());
        while (it.hasNext() && id.hasNext()) {
            var token = Actual.of(it.next());
            var diagnostic = Actual.of(id.next());
            if (token.startOffset() < diagnostic.startOffset()) {
                actuals.add(token);
                id.previous();
            } else if (diagnostic.startOffset() < token.startOffset()) {
                actuals.add(diagnostic);
                it.previous();
            } else {
                actuals.add(token);
                actuals.add(diagnostic);
            }
        }

        it.forEachRemaining(t -> actuals.add(Actual.of(t)));
        id.forEachRemaining(d -> actuals.add(Actual.of(d)));

        return actuals;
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

    private static Source loadTestSource(TestSource fileSource) {
        try {
            return switch (fileSource) {
                case FileSource f -> {
                    try (FileInputStream stream = new FileInputStream(f.getFile())) {
                        yield Source.named(f.getFile().getName()).of(Source.Content.read(stream));
                    }
                }
                case UriSource u -> Source.of(u.getUri());
                default -> throw new IllegalStateException("Unexpected test source " + fileSource);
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
}
