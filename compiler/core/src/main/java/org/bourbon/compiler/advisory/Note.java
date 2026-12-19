package org.bourbon.compiler.advisory;

public record Note(String message) {
    public static Note of(String message) {
        return new Note(message);
    }
}
