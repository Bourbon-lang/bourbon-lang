package org.bourbon.compiler.testengine.output;

import java.io.PrintWriter;
import java.io.StringWriter;

public class PrintStackTraceFormatter implements StackTraceFormatter {

    @Override
    @SuppressWarnings("printStackTrace")
    public String format(Throwable throwable) {
        var out = new StringWriter();
        throwable.printStackTrace(new PrintWriter(out, true));
        return out.toString();
    }

}
