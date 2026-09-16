package org.bourbon.compiler.testengine;


import java.util.Arrays;

import org.bourbon.compiler.Label;
import org.bourbon.compiler.Source;
import org.bourbon.compiler.diagnostic.Diagnostic;
import org.bourbon.compiler.testengine.scanner.TestCaseDiagnosticParser;
import org.junit.jupiter.api.extension.TestInstantiationException;

/// Parser errors factory
public class TestInitiationErrors {

    private TestInitiationErrors(Source source) {
        throw new UnsupportedOperationException("Do not instantiate!");
    }

    public static TestInstantiationException toException(Diagnostic diagnostic) {
        var label = diagnostic.labels().stream().filter(Label::isPrimary).findFirst()
                .orElseGet(diagnostic.labels()::getFirst);

        var message = "%s: %s on line %d, column %d".formatted(
                diagnostic.message(), label.message(), label.span().line(), label.span().column());

        var exception = new TestInstantiationException(message);

        var stackTrace = exception.getStackTrace();
        int i = 0;
        while (i < stackTrace.length) {
            var element = stackTrace[i];
            if (!element.getClassName().equals(TestCaseDiagnosticParser.DiagnosticReportWrapper.class.getName())) {
                break;
            }
            i++;
        }
        exception.setStackTrace(Arrays.copyOfRange(stackTrace, i, stackTrace.length));
        return exception;
    }

}
