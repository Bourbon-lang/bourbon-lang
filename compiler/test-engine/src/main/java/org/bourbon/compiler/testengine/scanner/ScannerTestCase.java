package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Source;

import java.util.List;

/// Canner test case metadata.
///
/// @param displayName Display name of the scanner test case
/// @param input Scanner input to be parsed for the test case
/// @param expectations list of expectations of the test case
public record ScannerTestCase(String displayName, Source input, List<Expectation> expectations) {
}
