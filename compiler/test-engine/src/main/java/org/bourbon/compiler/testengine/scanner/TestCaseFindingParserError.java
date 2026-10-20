package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.diagnostic.code.DiagnosticCode;

public enum TestCaseFindingParserError implements DiagnosticCode {
    CharacterExpected("TST0020", "Expected a specific character!"),
    NotAFinding("TST0021", "This is not a finding!"),
    ExpectDiagnosticCode("TST0022", "Expected  finding id!"),
    MissingDiagnosticCodeTitle("TST0023", "Finding message doesn't match finding id title!"),
    MessageDoesNotMatchCodeTitle("TST0024", "Finding message doesn't match finding id title!"),
    MissingSourceFileName("TST0025", "Missing source file name!"),
    MissingColumnOffset("TST0026", "Missing or empty column offset!"),
    MultiplePrimarySpans("TST0027", "Multiple primary spans!"),
    PrimarySourceLocationMismatch("TST0028", "Primary source location mismatch!"),
    MissingPrimarySpan("TST0029", "Finding primary span is missing!"),
    MissingLabelFragment("TST0030", "Source snippet fragment must be followed by a label fragment");

    private final String id;
    private final String title;

    TestCaseFindingParserError(String id, String title) {
        this.id = id;
        this.title = title;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String title() {
        return title;
    }
}
