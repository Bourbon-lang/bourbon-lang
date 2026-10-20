package org.bourbon.compiler;

import org.bourbon.compiler.util.Strings;
import org.jspecify.annotations.Nullable;

import java.util.StringJoiner;

public record Token(
        TokenType type,
        String lexeme,
        @Nullable Object literal,
        int line,
        int column,
        int startOffset,
        int length) {

    @Override
    public String toString() {
        var joiner = new StringJoiner(" ", type().name() + " ", "");
        joiner.add(Strings.quoted(lexeme));
        var literalString = literal == null ? "null" : Strings.quoted(literal.toString());
        joiner.add(literalString);
        joiner.add("@");

        var position = line + ":" + column;
        joiner.add(position);

        var range = "[" + startOffset+ ".." + end() + "]";
        joiner.add(range);

        return joiner.toString();
    }

    public int end() {
        return startOffset + length;
    }

}
