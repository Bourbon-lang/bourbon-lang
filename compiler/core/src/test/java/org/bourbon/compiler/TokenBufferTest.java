package org.bourbon.compiler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
