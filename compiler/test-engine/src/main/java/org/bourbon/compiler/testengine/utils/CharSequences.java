package org.bourbon.compiler.testengine.utils;

public final class CharSequences {
    private CharSequences() {
        throw new UnsupportedOperationException("Do not instantiate");
    }

    public static boolean equals(CharSequence a, CharSequence b) {
        if (a == b) return true;
        if (a instanceof String s1 && b instanceof String s2) return s1.equals(s2);

        if (a.length() != b.length()) return false;
        for (int i = 0; i < a.length(); i++) {
            if (a.charAt(i) != b.charAt(i)) return false;
        }
        return true;
    }
}
