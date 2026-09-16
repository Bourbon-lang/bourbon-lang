package org.bourbon.compiler.testengine.scanner;

import java.util.List;

import org.bourbon.compiler.Source;
import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Diagnostic;
import org.junit.platform.engine.UniqueId;

public record ScannerTestCase(String displayName, Source input, List<Token> expectedTokens, List<Diagnostic> expectedDiagnostics) {
}
