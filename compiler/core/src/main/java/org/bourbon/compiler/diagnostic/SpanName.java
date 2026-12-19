package org.bourbon.compiler.diagnostic;

import java.util.HashMap;
import java.util.Map;

public record SpanName(String name) implements CharSequence {
    public static final SpanName primary = new SpanName("primary");
    public static final SpanName enclosing = new SpanName("enclosing");
    public static final SpanName prefix = new SpanName("prefix");
    public static final SpanName origin = new SpanName("origin");
    public static final SpanName target = new SpanName("target");
    public static final SpanName start = new SpanName("start");
    public static final SpanName end = new SpanName("end");

    private static final Map<String, SpanName> WELL_KNOWN = new HashMap<>(Map.of(
            "primary", primary,
            "enclosing", enclosing,
            "prefix", prefix,
            "origin", origin,
            "target", target,
            "start", start,
            "end", end
    ));

    public static SpanName of(CharSequence name) {
        return SpanName.of(name.toString());
    }

    public static SpanName of(String name) {
        return WELL_KNOWN.computeIfAbsent(name, SpanName::new);
    }

    @Override
    public int length() {
        return name.length();
    }

    @Override
    public char charAt(int index) {
        return name.charAt(index);
    }

    @Override
    public CharSequence subSequence(int start, int end) {
        return name.subSequence(start, end);
    }

    @Override
    public String toString() {
        return name;
    }
}
