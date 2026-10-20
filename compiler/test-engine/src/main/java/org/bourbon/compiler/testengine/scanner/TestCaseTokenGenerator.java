package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Token;
import org.bourbon.compiler.literal.NumberLiteral;
import org.bourbon.compiler.util.Strings;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public class TestCaseTokenGenerator {

    private final Widths nameWidth = new Widths();
    private final Widths lexemeWidth = new Widths();
    private final Widths literalWidth = new Widths();
    private final Widths columnWidth = new Widths();
    private final List<Row> rows = new ArrayList<>();

    public boolean canAccept(Token token) {
        if (rows.isEmpty()) {
            return true;
        }
        var first = rows.getFirst();
        return first.hasLexeme() == hasCustomLexeme(token)
                && first.literalKind() == LiteralKind.of(token.literal());
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }

    public TestCaseTokenGenerator add(Token token) {
        var name = Alignment.left(token.type().name());
        var lexeme = formatLexeme(token);
        var literalKind = LiteralKind.of(token.literal());
        var literal = formatLiteral(token.literal());
        var column = Alignment.right(String.valueOf(token.column()));

        nameWidth.record(name);
        if (lexeme != null) lexemeWidth.record(lexeme);
        if (literal != null) literalWidth.record(literal);
        columnWidth.record(column);

        rows.add(new Row(name, lexeme, literalKind, literal, column));
        return this;
    }

    public Stream<String> generate() {
        return rows.stream().map(this::formatRow);
    }

    private String formatRow(Row row) {
        var out = new StringBuilder();
        nameWidth.append(out, row.name());

        if (row.lexeme() != null) {
            out.append(' ');
            lexemeWidth.append(out, row.lexeme());
        }

        if (row.literal() != null) {
            out.append(' ');
            literalWidth.append(out, row.literal());
        }

        out.append(" @ ");
        columnWidth.append(out, row.column());

        return out.toString();
    }

    private static boolean hasCustomLexeme(Token token) {
        var defaultLexeme = token.type().getDefaultLexeme();
        return defaultLexeme == null || !Objects.equals(defaultLexeme, token.lexeme());
    }

    private static @Nullable Alignment formatLexeme(Token token) {
        if (!hasCustomLexeme(token)) {
            return null;
        }
        return Alignment.left(Strings.quoted(token.lexeme()));
    }

    private static @Nullable Alignment formatLiteral(@Nullable Object literal) {
        return switch (literal) {
            case null -> null;
            case NumberLiteral number -> Alignment.decimal(number.toBigDecimal().toPlainString());
            case String string -> Alignment.left(Strings.quoted(string));
            default -> Alignment.left(literal.toString());
        };
    }

    private enum LiteralKind {
        NONE, NUMBER, OTHER;

        static LiteralKind of(@Nullable Object literal) {
            return switch (literal) {
                case null -> NONE;
                case NumberLiteral _ -> NUMBER;
                default -> OTHER;
            };
        }
    }

    private record Row(
            Alignment name,
            @Nullable Alignment lexeme,
            LiteralKind literalKind,
            @Nullable Alignment literal,
            Alignment column
    ) {
        boolean hasLexeme() {
            return lexeme != null;
        }
    }

    public record Alignment(String value, int anchor) {
        public static Alignment left(String value) {
            return new Alignment(value, 0);
        }

        public static Alignment right(String value) {
            return new Alignment(value, value.length());
        }

        public static Alignment decimal(String value) {
            int dot = value.indexOf('.');
            return new Alignment(value, dot >= 0 ? dot : value.length());
        }

        public int width() {
            return value().length();
        }

        public int leftWidth() {
            return anchor;
        }

        public int rightWidth() {
            return value.length() - anchor;
        }
    }

    private static final class Widths {
        private int maxLeft = 0;
        private int maxRight = 0;

        void record(Alignment alignment) {
            maxLeft = Math.max(maxLeft, alignment.leftWidth());
            maxRight = Math.max(maxRight, alignment.rightWidth());
        }

        void append(StringBuilder out, Alignment alignment) {
            int leftPad = maxLeft - alignment.leftWidth();
            int rightPad = maxRight - alignment.rightWidth();
            out.repeat(' ', leftPad);
            out.append(alignment.value());
            out.repeat(' ', rightPad);
        }
    }
}