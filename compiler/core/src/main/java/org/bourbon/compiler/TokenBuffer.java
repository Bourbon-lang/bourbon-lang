package org.bourbon.compiler;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

public final class TokenBuffer implements TokenSequence {

    public static Builder ofInputSize(int inputLength) {
        int size = Math.max(16, (inputLength >>> 2) + 1);
        return new Builder(size);
    }

    public static final class Builder implements TokenSink {
        private TokenType[] types;
        private int[] lengths;
        private int count = 0;

        private Builder(int size) {
            types = new TokenType[size];
            lengths = new int[size];
        }

        @Override
        public void accept(TokenType type, int length) {
            if (count == types.length) {
                types = Arrays.copyOf(types, types.length << 1);
                lengths = Arrays.copyOf(lengths, lengths.length << 1);
            }

            types[count] = type;
            lengths[count] = length;
            count++;
        }

        public TokenBuffer build(Source source) {
            return new TokenBuffer(source, this);
        }
    }

    private final Source source;
    private final TokenType[] types;
    private final int[] starts;


    private TokenBuffer(Source source, Builder sink) {
        this.source = source;
        this.types = Arrays.copyOf(sink.types, sink.count);
        this.starts = new int[sink.count + 1];
        System.arraycopy(sink.lengths, 0, starts, 1, sink.count);
        for (int i = 1; i < starts.length; i++) {
            starts[i] += starts[i - 1];
        }
        assert starts[sink.count] == source.length();
    }

    @Override
    public int count() {
        return types.length;
    }

    @Override
    public TokenType type(int index) {
        Objects.checkIndex(index, types.length);
        return types[index];
    }

    @Override
    public int length(int index) {
        Objects.checkIndex(index, types.length);
        return starts[index + 1] - starts[index];
    }

    @Override
    public int start(int index) {
        Objects.checkIndex(index, types.length);
        return starts[index];
    }

    @Override
    public int end(int index) {
        Objects.checkIndex(index, types.length);
        return starts[index + 1];
    }

    @Override
    public CharSequence lexeme(int index) {
        Objects.checkIndex(index, types.length);
        return source.subSequence(starts[index], starts[index + 1]);
    }

    public Token token(int index) {
        Objects.checkIndex(index, types.length);
        var startOffset = starts[index];
        var end = starts[index + 1];
        var length = end - startOffset;
        var lexeme = source.subSequence(startOffset, end);
        var lines = source.lineOffsets();
        var line = lines.lineNumberOf(startOffset);
        var column = lines.columnNumberOf(startOffset);
        return new Token(types[index], lexeme.toString(), null, line, column, startOffset, length);
    }

    public List<Token> toList() {
        return IntStream.range(0, types.length)
                .mapToObj(this::token)
                .toList();
    }
}
