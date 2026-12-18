package org.bourbon.compiler;

import org.bourbon.compiler.junit.CharSequenceContract;
import org.bourbon.compiler.junit.JetCheck;
import org.jetbrains.jetCheck.Generator;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SourceCharSequenceTest {

    @Nested
    class SourceContract implements CharSequenceContract {
        @Override
        public @NonNull CharSequence create(@NonNull String content) {
            return Source.of(content);
        }

        @Test
        void subSequenceReturnsSpanBackedByContent() {
            JetCheck.forAll(JetCheck.slices(), s -> {
                var source = Source.of(s.base());
                var span = (Source.Span) source.subSequence(s.start(), s.end());

                assertSame(source.content(), span.content());
                assertEquals(s.start(), span.offset());
                assertEquals(s.length(), span.length());
            });
        }
    }

    @Nested
    class DirectSpanContract implements CharSequenceContract {
        @Override
        public @NonNull CharSequence create(@NonNull String content) {
            return new Source.Span(content, 0, content.length());
        }
    }

    @Nested
    class OffsetSpanContract implements CharSequenceContract {
        private static final String PREFIX = "<<<prefix>>>";
        private static final String SUFFIX = "<<<suffix>>>";

        @Override
        public @NonNull CharSequence create(String content) {
            return new Source.Span(PREFIX + content + SUFFIX, PREFIX.length(), content.length());
        }
    }

    @Nested
    class StringBuilderBackedSpanContract implements CharSequenceContract {
        @Override
        public @NonNull CharSequence create(@NonNull String content) {
            var sb = new StringBuilder("pre:").append(content).append(":post");
            return new Source.Span(sb, 4, content.length());
        }
    }

    @Test
    void nestedSpansAreFlattened() {
        JetCheck.forAll(JetCheck.nestedSlices(), s -> {
            var s1 = new Source.Span(s.base(), s.start(), s.length());
            var viaSubSequence = (Source.Span) s1.subSequence(s.nestedStart(), s.nestedEnd());
            var viaConstructor = new Source.Span(s1, s.nestedStart(), s.nestedLength());

            assertSame(s.base(), viaSubSequence.content());
            assertSame(s.base(), viaConstructor.content());
            assertEquals(viaSubSequence, viaConstructor);
            assertEquals(s.nestedOracle(), viaSubSequence.toString());
        });
    }

    @Test
    void fullRangeSubSequenceReturnsSameInstance() {
        JetCheck.forAll(JetCheck.slices(), s -> {
            var span = new Source.Span(s.base(), s.start(), s.length());
            assertSame(span, span.subSequence(0, span.length()));
        });
    }

    @Test
    void constructorRejectsOutOfBoundsRanges() {
        assertThrows(IndexOutOfBoundsException.class, () -> new Source.Span("abc", -1, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> new Source.Span("abc", 0, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> new Source.Span("abc", 2, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> new Source.Span("abc", 4, 0));
        assertThrows(IndexOutOfBoundsException.class, () -> new Source.Span("abc", Integer.MAX_VALUE, 1));
    }

    @Test
    @SuppressWarnings("AssertBetweenInconvertibleTypes")
    void valueEqualityAndHashCodeAcrossDifferentOffsets() {
        record Triple(String prefix, String middle, String suffix) {}
        var triples = Generator.from(data -> new Triple(
                data.generate(JetCheck.strings()),
                data.generate(JetCheck.strings()),
                data.generate(JetCheck.strings())
        ));

        JetCheck.forAll(triples, t -> {
            var a = new Source.Span(t.middle(), 0, t.middle().length());
            var b = new Source.Span(t.prefix() + t.middle() + t.suffix(), t.prefix().length(), t.middle().length());

            assertEquals(a, b);
            assertEquals(b, a);
            assertEquals(a.hashCode(), b.hashCode());
            assertEquals(t.middle().hashCode(), a.hashCode());
            assertNotEquals(a, t.middle());
            assertNotEquals(t.middle(), a);
        });
    }
}
