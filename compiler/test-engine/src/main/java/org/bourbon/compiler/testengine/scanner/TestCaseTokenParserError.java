package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.diagnostic.code.DiagnosticCode;

public enum TestCaseTokenParserError implements DiagnosticCode {
    InvalidTokenName("TST0011", "Invalid token name"),
    UnrecognisedToken("TST0012", "Unrecognised Token"),
    MissingLexeme("TST0013", "Missing lexeme"),
    MissingAtSymbol("TST0015", "Missing '@' symbol in token assertion line"),
    InvalidSpanRangeStart("TST0016", "Span range starting bracket expected"),
    InvalidRangeSeparator("TST0017", "Invalid or missing span range separator"),
    InvalidSpanRangeEnd("TST0018", "Missing closing bracket at the end of the span range");

    private final String id;
    private final String title;

    TestCaseTokenParserError(String id, String title) {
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
