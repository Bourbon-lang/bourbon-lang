package org.bourbon.compiler;

import org.bourbon.compiler.diagnostic.Diagnostic;
import org.bourbon.compiler.diagnostic.code.Catalog;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.junit.JetCheck;
import org.jetbrains.jetCheck.Generator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class TokenBufferTest {

    private TokenBuffer buffer;

    @BeforeEach
    public void setUp() {
        var builder = TokenBuffer.ofInputSize(1024);
        builder.accept(TokenType.SHEBANG, 19);
        builder.accept(TokenType.NEWLINE, 1);
        builder.accept(TokenType.EOF, 0);

        buffer = builder.build(Source.of("""
            #!/usr/bin/env java
            """));
    }

    @Test
    public void count() {
        assertEquals(3, buffer.count());
    }

    @DisplayName("type(N)")
    @ParameterizedTest(name = "type({0})")
    @CsvSource({"0, SHEBANG", "1, NEWLINE", "2, EOF"})
    public void type(int index, TokenType expected) {
        assertEquals(expected, buffer.type(index));
    }

    @DisplayName("start(N)")
    @ParameterizedTest(name = "start({0})")
    @CsvSource({"0, 0", "1, 19", "2, 20"})
    public void start(int index, int start) {
        assertEquals(start, buffer.start(index));
    }

    @DisplayName("end(N)")
    @ParameterizedTest(name = "end({0})")
    @CsvSource({"0, 19", "1, 20", "2, 20"})
    public void end(int index, int end) {
        assertEquals(end, buffer.end(index));
    }

    @DisplayName("length(N)")
    @ParameterizedTest(name = "length({0})")
    @CsvSource({"0, 19", "1, 1", "2, 0"})
    public void length(int index, int length) {
        assertEquals(length, buffer.length(index));
    }

    @Nested
    class Properties {

        private static final TokenType[] ALL_TYPES = TokenType.values();
        private static final String[] SCANNER_FRAGMENTS = {
                " ", "\t", "\n", "\r", "\r\n",
                "//", "/*", "*/", "/*/", "/**",
                "/", "/=", "*", "**", "*.", "*=",
                "+", "++", "+=", "-", "--", "-=", "->",
                "=", "==", "===", "=>", "!", "!=", "!==",
                "<", "<=", "<=>", ">", ">=",
                ".", "..", "...", "?", "?.",
                "&", "&&", "&&=", "&=", "|", "||", "||=", "|=",
                "%", "%=", "~", "~=", ",", ":", ";", "(", ")", "{", "}", "[", "]", "`", "^",
                "#", "$", "0", "1", "9", "_", "e", "E", "a", "f", "z", "k", "é", "😀"
        };

        record Segment(TokenType type, int length) {}
        record PartitionedInput(String content, List<Segment> segments) {}

        private static Generator<PartitionedInput> partitionedInputs(int minLength, int maxLength, int maxSegmentLength) {
            return Generator.from(data -> {
                String content = data.generate(JetCheck.strings());
                while (content.length() < minLength) {
                    content = content + data.generate(JetCheck.strings());
                }
                if (content.length() > maxLength) {
                    content = content.substring(0, maxLength);
                }

                var segments = new ArrayList<Segment>();
                int pos = 0;
                while (pos < content.length()) {
                    int remaining = content.length() - pos;
                    int len = data.generate(Generator.integers(0, Math.min(remaining, maxSegmentLength)));
                    // Avoid infinite 0-length runs
                    if (len == 0 && !segments.isEmpty() && segments.getLast().length() == 0) {
                        len = 1;
                    }
                    var type = ALL_TYPES[data.generate(Generator.integers(0, ALL_TYPES.length - 1))];
                    segments.add(new Segment(type, len));
                    pos += len;
                }
                segments.add(new Segment(TokenType.EOF, 0));
                return new PartitionedInput(content, segments);
            });
        }

        private static Generator<String> scannerInputs() {
            return Generator.from(data -> {
                if (data.generate(Generator.integers(0, 2)) == 0) {
                    return data.generate(JetCheck.strings());
                }
                int count = data.generate(Generator.integers(0, 40));
                var sb = new StringBuilder();
                for (int i = 0; i < count; i++) {
                    sb.append(SCANNER_FRAGMENTS[data.generate(Generator.integers(0, SCANNER_FRAGMENTS.length - 1))]);
                }
                return sb.toString();
            });
        }

        @Test
        void roundTripContiguityAndTokenConsistency() {
            JetCheck.forAll(partitionedInputs(0, 64, 16), input -> {
                var source = Source.of(input.content());
                var builder = TokenBuffer.ofInputSize(source.length());
                for (var seg : input.segments()) {
                    builder.accept(seg.type(), seg.length());
                }
                var buf = builder.build(source);

                assertEquals(input.segments().size(), buf.count());
                assertLosslessAndContiguous(source, buf);

                var tokens = buf.toList();
                assertEquals(buf.count(), tokens.size());
                for (int i = 0; i < buf.count(); i++) {
                    var seg = input.segments().get(i);
                    assertEquals(seg.type(), buf.type(i));
                    assertEquals(seg.length(), buf.length(i));

                    var token = tokens.get(i);
                    assertEquals(buf.type(i), token.type());
                    assertEquals(buf.start(i), token.startOffset());
                    assertEquals(buf.length(i), token.length());
                    assertEquals(buf.lexeme(i).toString(), token.lexeme());
                }
            });
        }

        @Test
        void resizesCleanlyBeyondInitialCapacity() {
            JetCheck.forAll(partitionedInputs(80, 120, 1), input -> {
                var source = Source.of(input.content());
                var builder = TokenBuffer.ofInputSize(source.length());
                for (var seg : input.segments()) {
                    builder.accept(seg.type(), seg.length());
                }
                var buf = builder.build(source);

                assertTrue(buf.count() > 80);
                assertLosslessAndContiguous(source, buf);
                for (int i = 0; i < buf.count(); i++) {
                    assertEquals(input.segments().get(i).type(), buf.type(i));
                    assertEquals(input.segments().get(i).length(), buf.length(i));
                }
            });
        }

        @Test
        void outOfBoundsIndicesThrow() {
            JetCheck.forAll(partitionedInputs(0, 32, 8), input -> {
                var source = Source.of(input.content());
                var builder = TokenBuffer.ofInputSize(source.length());
                for (var seg : input.segments()) {
                    builder.accept(seg.type(), seg.length());
                }
                var buf = builder.build(source);
                int count = buf.count();

                assertThrows(IndexOutOfBoundsException.class, () -> buf.type(-1));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.type(count));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.start(-1));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.start(count));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.end(-1));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.end(count));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.length(-1));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.length(count));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.lexeme(-1));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.lexeme(count));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.token(-1));
                assertThrows(IndexOutOfBoundsException.class, () -> buf.token(count));
            });
        }

        @Test
        void scannerProducesLosslessTokenBuffer() {
            var catalog = Catalog.builder()
                    .add(DiagnosticCode::standardErrorCodes)
                    .build();

            JetCheck.forAll(scannerInputs(), text -> {
                var source = Source.of(text);
                var builder = TokenBuffer.ofInputSize(source.length());

                Effects.handle(() -> new Scanner(source).scanTokens(builder))
                        .with(Catalog.Handler.class, catalog)
                        .with(Diagnostic.Handler.class, _ -> {})
                        .get();

                var buf = builder.build(source);
                assertTrue(buf.count() >= 1, "Must emit at least EOF");
                assertLosslessAndContiguous(source, buf);

                int last = buf.count() - 1;
                assertEquals(TokenType.EOF, buf.type(last));
                assertEquals(0, buf.length(last));
                assertEquals(source.length(), buf.start(last));

                for (int i = 0; i < last; i++) {
                    assertTrue(buf.length(i) > 0, "Non-EOF token at index " + i + " must have positive length");
                }
            });
        }

        private static void assertLosslessAndContiguous(Source source, TokenBuffer buf) {
            assertEquals(0, buf.start(0), "First token must start at 0");
            assertEquals(source.length(), buf.end(buf.count() - 1), "Last token must end at source.length()");

            var reconstructed = new StringBuilder(source.length());
            for (int i = 0; i < buf.count(); i++) {
                int start = buf.start(i);
                int end = buf.end(i);
                int length = buf.length(i);
                CharSequence lexeme = buf.lexeme(i);

                assertEquals(end - start, length, "length(i) == end(i) - start(i)");
                assertEquals(length, lexeme.length(), "lexeme(i).length() == length(i)");
                if (i + 1 < buf.count()) {
                    assertEquals(end, buf.start(i + 1), "Adjacent tokens must be contiguous");
                }
                reconstructed.append(lexeme);
            }
            assertEquals(source.toString(), reconstructed.toString(), "Reconstructed source must match verbatim");
        }
    }
}
