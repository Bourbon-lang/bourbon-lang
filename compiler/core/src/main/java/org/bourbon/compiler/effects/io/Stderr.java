package org.bourbon.compiler.effects.io;

import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;

import java.io.PrintStream;

@Effect
@SuppressWarnings("unused")
public final class Stderr {

    private Stderr() {
        throw new UnsupportedOperationException("Cannot instantiate a Stderr effect");
    }

    @Effect.Handler
    public interface Handler extends OutputHandler {}

    public static void write(byte[] buffer, int offset, int length) {
        Effects.get(Stderr.Handler.class).write(buffer, offset, length);
    }

    public static void write(byte[] buffer) {
        Effects.get(Stderr.Handler.class).write(buffer);
    }

    public static void print(CharSequence string) {
        Effects.get(Stderr.Handler.class).print(string);
    }

    public static void print(int integer) {
        Effects.get(Stderr.Handler.class).print(integer);
    }

    public static void print(long l) {
        Effects.get(Stderr.Handler.class).print(l);
    }

    public static void print(float f) {
        Effects.get(Stderr.Handler.class).print(f);
    }

    public static void print(double d) {
        Effects.get(Stderr.Handler.class).print(d);
    }

    public static void print(char c) {
        Effects.get(Stderr.Handler.class).print(c);
    }

    public static void print(boolean b) {
        Effects.get(Stderr.Handler.class).print(b);
    }

    public static void print(short s) {
        Effects.get(Stderr.Handler.class).print(s);
    }

    public static void println() {
        Effects.get(Stderr.Handler.class).println();
    }

    public static void println(String string) {
        Effects.get(Stderr.Handler.class).println(string);
    }

    public static void println(int integer) {
        Effects.get(Stderr.Handler.class).println(integer);
    }

    public static void println(long l) {
        Effects.get(Stderr.Handler.class).println(l);
    }

    public static void println(float f) {
        Effects.get(Stderr.Handler.class).println(f);
    }

    public static void println(double d) {
        Effects.get(Stderr.Handler.class).println(d);
    }

    public static void println(char c) {
        Effects.get(Stderr.Handler.class).println(c);
    }

    public static void println(boolean b) {
        Effects.get(Stderr.Handler.class).println(b);
    }

    public static void println(short s) {
        Effects.get(Stderr.Handler.class).println(s);
    }

    public static void printf(String format, Object... args) {
        Effects.get(Stderr.Handler.class).printf(format, args);
    }

    private static final Stderr.Handler SYSTEM_ERR = new Stderr.ErrorOutput(System.err);

    public static Stderr.Handler of(PrintStream stream) {
        return new ErrorOutput(stream);
    }

    public static Stderr.Handler system() {
        return SYSTEM_ERR;
    }

    static class ErrorOutput
            extends OutputHandler.JavaPrintStreamOutput
            implements Stderr.Handler {

        public ErrorOutput(PrintStream printStream) {
            super(printStream);
        }
    }
}
