package org.bourbon.compiler.junit;

import org.jline.utils.AttributedString;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

public final class CompilerAssertions {

    private CompilerAssertions() {
        // Utility class for compiler test assertions
    }

    private static final Pattern SGR_PATTERN = Pattern.compile("\u001B\\[([0-9;]*)m");

    /// Normalizes ANSI Select Graphic Rendition (SGR) escape sequences into a canonical form:
    /// - Sorts semicolon-delimited parameter codes numerically (e.g. `\u001B[31;1m` -> `\u001B[1;31m`)
    /// - Normalizes empty reset codes (`\u001B[m` -> `\u001B[0m`)
    ///
    /// @param input the ANSI string to canonicalize
    /// @return canonicalized ANSI string
    public static String canonicalizeAnsi(String input) {
        var matcher = SGR_PATTERN.matcher(input);
        var sb = new StringBuilder();
        while (matcher.find()) {
            String params = matcher.group(1);
            String replacement;
            if (params.isEmpty() || params.equals("0")) {
                replacement = "\u001B[0m";
            } else {
                String sorted = Arrays.stream(params.split(";"))
                        .filter(s -> !s.isBlank())
                        .map(Integer::parseInt)
                        .distinct()
                        .sorted()
                        .map(String::valueOf)
                        .collect(Collectors.joining(";"));
                replacement = "\u001B[" + (sorted.isEmpty() ? "0" : sorted) + "m";
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    /// Asserts that two strings with ANSI escape sequences are semantically equivalent.
    ///
    /// Uses JLine's {@link AttributedString#fromAnsi(String)} for order-insensitive attribute
    /// comparison, and falls back to asserting on canonicalized strings so test runners and IDEs
    /// display a clear, side-by-side string diff when the assertion fails.
    ///
    /// @param expected expected ANSI string
    /// @param actual actual ANSI string
    public static void assertAnsiEquals(String expected, String actual) {
        assertAnsiEquals(null, expected, actual);
    }

    /// Asserts that two strings with ANSI escape sequences are semantically equivalent.
    ///
    /// Uses JLine's {@link AttributedString#fromAnsi(String)} for order-insensitive attribute
    /// comparison, and falls back to asserting on canonicalized strings so test runners and IDEs
    /// display a clear, side-by-side string diff when the assertion fails.
    ///
    /// @param message assertion failure message
    /// @param expected expected ANSI string
    /// @param actual actual ANSI string
    public static void assertAnsiEquals(@Nullable String message, String expected, String actual) {
        var exp = AttributedString.fromAnsi(expected);
        var act = AttributedString.fromAnsi(actual);
        if (!exp.equals(act)) {
            assertEquals(canonicalizeAnsi(expected), canonicalizeAnsi(actual), message);
        }
    }
}