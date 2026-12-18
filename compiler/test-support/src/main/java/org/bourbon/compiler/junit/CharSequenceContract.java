package org.bourbon.compiler.junit;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/// Reusable JUnit Jupiter contract test mixin verifying that a {@link CharSequence}
/// implementation behaves consistently with {@link String} across boundary cases
/// and JetCheck property-based slices.
public interface CharSequenceContract {

    List<String> EDGE_CASES = List.of(
            "",
            "a",
            "ab",
            "hello",
            "line1\nline2\r\nline3",
            " \t ",
            "café",
            "a😀b",
            "😀🧪"
    );

    /// Creates a {@link CharSequence} under test representing {@code content}.
    CharSequence create(String content);

    @Test
    default void charSequenceEdgeCasesMatchString() {
        for (String expected : EDGE_CASES) {
            assertMatchesOracle(expected, create(expected));
        }
    }

    @Test
    default void charSequencePropertyMatchesString() {
        JetCheck.forAll(JetCheck.strings(), expected ->
                assertMatchesOracle(expected, create(expected)));
    }

    @Test
    default void subSequenceEdgeCasesMatchString() {
        for (String expected : EDGE_CASES) {
            CharSequence seq = create(expected);
            int len = expected.length();
            assertMatchesOracle("", seq.subSequence(0, 0));
            assertMatchesOracle(expected, seq.subSequence(0, len));
            assertMatchesOracle("", seq.subSequence(len, len));
            if (len > 0) {
                assertMatchesOracle(expected.substring(0, 1), seq.subSequence(0, 1));
                assertMatchesOracle(expected.substring(len - 1, len), seq.subSequence(len - 1, len));
            }
        }
    }

    @Test
    default void nestedSubSequencesMatchString() {
        JetCheck.forAll(JetCheck.nestedSlices(), s -> {
            CharSequence sub1 = create(s.base()).subSequence(s.start(), s.end());
            assertMatchesOracle(s.oracle(), sub1);

            CharSequence sub2 = sub1.subSequence(s.nestedStart(), s.nestedEnd());
            assertMatchesOracle(s.nestedOracle(), sub2);
        });
    }

    @Test
    default void charAtOutOfBoundsThrows() {
        for (String expected : EDGE_CASES) {
            CharSequence seq = create(expected);
            int len = expected.length();
            assertThrows(IndexOutOfBoundsException.class, () -> seq.charAt(-1));
            assertThrows(IndexOutOfBoundsException.class, () -> seq.charAt(len));
            assertThrows(IndexOutOfBoundsException.class, () -> seq.charAt(len + 1));
        }
    }

    @Test
    default void subSequenceOutOfBoundsThrows() {
        for (String expected : EDGE_CASES) {
            CharSequence seq = create(expected);
            int len = expected.length();
            assertThrows(IndexOutOfBoundsException.class, () -> seq.subSequence(-1, 0));
            assertThrows(IndexOutOfBoundsException.class, () -> seq.subSequence(0, len + 1));
            assertThrows(IndexOutOfBoundsException.class, () -> seq.subSequence(-1, len + 1));
            if (len > 0) {
                assertThrows(IndexOutOfBoundsException.class, () -> seq.subSequence(1, 0));
                assertThrows(IndexOutOfBoundsException.class, () -> seq.subSequence(len, len - 1));
            }
        }
    }

    private static void assertMatchesOracle(String expected, CharSequence actual) {
        assertEquals(expected.length(), actual.length(), "length()");
        assertEquals(expected.isEmpty(), actual.isEmpty(), "isEmpty()");
        assertEquals(expected, actual.toString(), "toString()");
        assertEquals(0, CharSequence.compare(actual, expected), "CharSequence.compare()");
        for (int i = 0; i < expected.length(); i++) {
            assertEquals(expected.charAt(i), actual.charAt(i), "charAt(" + i + ")");
        }
        assertArrayEquals(expected.chars().toArray(), actual.chars().toArray(), "chars()");
        assertArrayEquals(expected.codePoints().toArray(), actual.codePoints().toArray(), "codePoints()");
    }
}
