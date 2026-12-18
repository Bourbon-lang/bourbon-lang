package org.bourbon.compiler.junit;

import org.jetbrains.jetCheck.Generator;
import org.jetbrains.jetCheck.PropertyChecker;

import java.util.function.Consumer;

/// Concise helper methods for running JetCheck property-based tests inside Jupiter {@code @Test} methods.
public final class JetCheck {

    private static final String INTERESTING_CHARS =
            "abcXYZ019 \t\r\n!@#$%^&*()_+-=[]{};':\",./<>?\\|`~éñΩ";
    private static final String[] SURROGATE_PAIRS = {"😀", "🧪", "𐐷"};

    private JetCheck() {}

    /// Runs a JetCheck property using a JUnit-assertion-friendly {@link Consumer}
    /// (avoiding {@code return true;} boilerplate).
    public static <T> void forAll(Generator<T> generator, Consumer<T> assertion) {
        PropertyChecker.forAll(generator, value -> {
            assertion.accept(value);
            return true;
        });
    }

    /// Generates strings containing ASCII, whitespace, newlines, BMP Unicode,
    /// and occasional UTF-16 surrogate pairs.
    public static Generator<String> strings() {
        return Generator.from(data -> {
            int targetLength = data.generate(Generator.integers(0, 64));
            var sb = new StringBuilder(targetLength);
            while (sb.length() < targetLength) {
                if (targetLength - sb.length() >= 2 && data.generate(Generator.integers(0, 11)) == 0) {
                    sb.append(SURROGATE_PAIRS[data.generate(Generator.integers(0, SURROGATE_PAIRS.length - 1))]);
                } else {
                    sb.append(INTERESTING_CHARS.charAt(data.generate(Generator.integers(0, INTERESTING_CHARS.length() - 1))));
                }
            }
            return sb.toString();
        });
    }

    /// A string paired with a valid half-open range {@code [start, end)}.
    public record Slice(String base, int start, int end) {
        public int length() {
            return end - start;
        }

        public String oracle() {
            return base.substring(start, end);
        }
    }

    /// A string paired with two nested valid half-open ranges: {@code [start, end)}
    /// and {@code [nestedStart, nestedEnd)} relative to the first slice.
    public record NestedSlice(String base, int start, int end, int nestedStart, int nestedEnd) {
        public int length() {
            return end - start;
        }

        public int nestedLength() {
            return nestedEnd - nestedStart;
        }

        public String oracle() {
            return base.substring(start, end);
        }

        public String nestedOracle() {
            return base.substring(start + nestedStart, start + nestedEnd);
        }
    }

    public static Generator<Slice> slices() {
        return Generator.from(data -> {
            String base = data.generate(strings());
            int start = data.generate(Generator.integers(0, base.length()));
            int end = data.generate(Generator.integers(start, base.length()));
            return new Slice(base, start, end);
        });
    }

    public static Generator<NestedSlice> nestedSlices() {
        return Generator.from(data -> {
            var outer = data.generate(slices());
            int nestedStart = data.generate(Generator.integers(0, outer.length()));
            int nestedEnd = data.generate(Generator.integers(nestedStart, outer.length()));
            return new NestedSlice(outer.base(), outer.start(), outer.end(), nestedStart, nestedEnd);
        });
    }
}
