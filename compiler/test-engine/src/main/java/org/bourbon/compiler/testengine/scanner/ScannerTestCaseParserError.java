package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Source;
import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.SourceAnnotation;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.junit.jupiter.api.extension.TestInstantiationException;

import java.util.List;
import java.util.stream.Stream;

public enum ScannerTestCaseParserError implements DiagnosticCode {
    MissingSectionHeader("TST0001", "Missing or incomplete test case header block"),
    MissingDisplayName("TST0002", "Missing test case description"),
    UnexpectedEndOfLine("TST0003", "Unexpected end of line"),
    UnexpectedEndOfFile("TST0004", "Unexpected end of file"),
    NumericValueExpected("TST0005", "Expected numeric value");

    public static final List<Class<? extends DiagnosticCode>> ERROR_CODE_ENUMS = List.of(
            ScannerTestCaseParserError.class,
            TestCaseTokenParserError.class,
            TestCaseFindingParserError.class);

    private final String id;
    private final String title;

    ScannerTestCaseParserError(String id, String title) {
        this.id = id;
        this.title = title;
    }

    public static Stream<DiagnosticCode> scannerParserErrors() {
        return ERROR_CODE_ENUMS.stream().flatMap(c -> Stream.of(c.getEnumConstants()));
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String title() {
        return title;
    }

    public interface ErrorReporter {
        Source source();

        default TestInstantiationException error(Advisory.AdvisoryBuilder advisory) {
            return error(advisory.submit());
        }

        default TestInstantiationException error(Advisory advisory) {
            var code = advisory.code();
            return new TestInstantiationException("Failed to parse %s: %s[%s]: %s"
                    .formatted(source().name(), advisory.severity(), code.id(), advisory.message()));
        }

        default SourceAnnotation primary(String message) {
            return SourceAnnotation.of(currentSpan(), message);
        }

        default SourceSpan currentSpan() {
            return source().currentSpan();
        }
    }
}
