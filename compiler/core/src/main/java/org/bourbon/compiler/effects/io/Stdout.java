package org.bourbon.compiler.effects.io;

import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;

import java.io.PrintStream;

@Effect
@SuppressWarnings("unused")
public final class Stdout {

    private Stdout() {
        throw new UnsupportedOperationException("Cannot instantiate a Stdout effect");
    }

    @Effect.Handler
    public interface Handler extends OutputHandler {}

    public static void write(byte[] buffer, int offset, int length) {
        Effects.get(Stdout.Handler.class).write(buffer, offset, length);
    }

    public static void write(byte[] buffer) {
        Effects.get(Stdout.Handler.class).write(buffer);
    }

    public static void print(String string) {
        Effects.get(Stdout.Handler.class).print(string);
    }

    public static void print(int integer) {
        Effects.get(Stdout.Handler.class).print(integer);
    }

    public static void print(long l) {
        Effects.get(Stdout.Handler.class).print(l);
    }

    public static void print(float f) {
        Effects.get(Stdout.Handler.class).print(f);
    }

    public static void print(double d) {
        Effects.get(Stdout.Handler.class).print(d);
    }

    public static void print(char c) {
        Effects.get(Stdout.Handler.class).print(c);
    }

    public static void print(boolean b) {
        Effects.get(Stdout.Handler.class).print(b);
    }

    public static void print(short s) {
        Effects.get(Stdout.Handler.class).print(s);
    }

    public static void println() {
        Effects.get(Stdout.Handler.class).println();
    }

    public static void println(String string) {
        Effects.get(Stdout.Handler.class).println(string);
    }

    public static void println(int integer) {
        Effects.get(Stdout.Handler.class).println(integer);
    }

    public static void println(long l) {
        Effects.get(Stdout.Handler.class).println(l);
    }

    public static void println(float f) {
        Effects.get(Stdout.Handler.class).println(f);
    }

    public static void println(double d) {
        Effects.get(Stdout.Handler.class).println(d);
    }

    public static void println(char c) {
        Effects.get(Stdout.Handler.class).println(c);
    }

    public static void println(boolean b) {
        Effects.get(Stdout.Handler.class).println(b);
    }

    public static void println(short s) {
        Effects.get(Stdout.Handler.class).println(s);
    }

    public static Stdout.Handler of(PrintStream stream) {
        return new Stdout.StandardOutput(stream);
    }

    private static final Stdout.Handler SYSTEM_OUT = new StandardOutput(System.out);
    public static Stdout.Handler system() {
        return SYSTEM_OUT;
    }

    public static class StandardOutput
            extends OutputHandler.JavaPrintStreamOutput
            implements Stdout.Handler {

        public StandardOutput(PrintStream printStream) {
            super(printStream);
        }
    }
}
