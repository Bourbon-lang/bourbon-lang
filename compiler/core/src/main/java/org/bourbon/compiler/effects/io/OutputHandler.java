package org.bourbon.compiler.effects.io;

import org.bourbon.compiler.util.Exceptions;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.PrintStream;
import java.util.Objects;

public interface OutputHandler extends PrintWriter.Handler {
    void write(byte[] buffer, int offset, int length);

    default void write(byte[] buffer) {
        write(buffer, 0, buffer.length);
    }

    class JavaPrintStreamOutput implements OutputHandler {
        private final PrintStream printStream;

        public JavaPrintStreamOutput(PrintStream printStream) {
            this.printStream = printStream;
        }

        @Override
        public void write(byte[] buffer, int offset, int length) {
            printStream.write(buffer, offset, length);
        }

        @Override
        public void write(byte[] buffer) {
            try {
                printStream.write(buffer);
            } catch (IOException e) {
                throw Exceptions.sneakyThrow(e);
            }
        }

        @Override
        public void printf(String format, Object... args) {
            printStream.printf(format, args);
        }

        @Override
        public void print(CharSequence message) {
            printStream.print(message);
        }

        @Override
        public void print(int integer) {
            printStream.print(integer);
        }

        @Override
        public void print(long l) {
            printStream.print(l);
        }

        @Override
        public void print(float f) {
            printStream.print(f);
        }

        @Override
        public void print(double d) {
            printStream.print(d);
        }

        @Override
        public void print(char c) {
            printStream.print(c);
        }

        @Override
        public void print(boolean b) {
            printStream.print(b);
        }

        @Override
        public void println() {
            printStream.println();
        }

        @Override
        public void println(String string) {
            printStream.println(string);
        }

        @Override
        public void println(int integer) {
            printStream.println(integer);
        }

        @Override
        public void println(long l) {
            printStream.println(l);
        }

        @Override
        public void println(float f) {
            printStream.println(f);
        }

        @Override
        public void println(double d) {
            printStream.println(d);
        }

        @Override
        public void println(char c) {
            printStream.println(c);
        }

        @Override
        public void println(boolean b) {
            printStream.println(b);
        }

        @Override
        public boolean equals(@Nullable Object obj) {
            if (obj == this) return true;
            if (obj == null || obj.getClass() != this.getClass()) return false;
            var that = (JavaPrintStreamOutput) obj;
            return Objects.equals(this.printStream, that.printStream);
        }

        @Override
        public int hashCode() {
            return Objects.hash(printStream);
        }

        @Override
        public String toString() {
            return "JavaPrintStream[" + "printStream=" + printStream + ']';
        }

    }
}
