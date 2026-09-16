package org.bourbon.compiler.testengine.output;

import org.junit.platform.launcher.TestExecutionListener;

import java.io.PrintWriter;

public class JsonTestOutputListener implements TestExecutionListener {
    private final PrintWriter out;

    public JsonTestOutputListener(PrintWriter out) {this.out = out;}
}
