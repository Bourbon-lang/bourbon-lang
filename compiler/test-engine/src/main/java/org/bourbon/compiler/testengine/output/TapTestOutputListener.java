package org.bourbon.compiler.testengine.output;

import org.jline.terminal.Terminal;
import org.jline.utils.AttributedCharSequence;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.AttributedStyle;
import org.jspecify.annotations.Nullable;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.FileEntry;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicIntegerArray;

public class TapTestOutputListener implements TestExecutionListener {
    public static final int INDENT_WIDTH = 4;
    public static final AttributedStyle FAINT = AttributedStyle.DEFAULT.faint();
    public static final AttributedStyle BOLD = AttributedStyle.BOLD;
    public static final AttributedStyle UNDERLINE = AttributedStyle.DEFAULT.underline();
    public static final AttributedStyle DEFAULT = AttributedStyle.DEFAULT;
    public static final AttributedStyle RED = AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
    public static final AttributedStyle SKIPPED = AttributedStyle.DEFAULT.foreground(AttributedStyle.YELLOW).faint();
    public static final AttributedStyle NOT_OK = AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
    public static final AttributedStyle OK = AttributedStyle.BOLD.foreground(AttributedStyle.GREEN);

    private final Terminal out;
    private final StackTraceFormatter stackTraceFormatter;

    private int indentLevel = 0;
    private @Nullable TestPlan testPlan = null;

    private AtomicIntegerArray nextTestIndex = new AtomicIntegerArray(1);
    private final ConcurrentHashMap<TestIdentifier, List<ReportEntry>> reportEntries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<TestIdentifier, List<FileEntry>> fileEntries = new ConcurrentHashMap<>();

    public TapTestOutputListener(Terminal out, StackTraceFormatter stackTraceFormatter) {
        this.out = out;
        this.stackTraceFormatter = stackTraceFormatter;
    }

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        this.testPlan = testPlan;
        printTapVersion();
        var rootIdentifiers = rootIdentifiers();
        switch (rootIdentifiers.size()) {
            case 0 -> printTestCount(0);
            case 1 -> {
                var first = rootIdentifiers.iterator().next();
                var children = testPlan.getChildren(first);
                printTestCount(children.size());
            }

            default -> printTestCount(rootIdentifiers.size());
        }

        nextTestIndex = new AtomicIntegerArray(testPlanDepth());
        nextTestIndex.set(0, 1);
    }

    private int testPlanDepth() {
        var testPlan = requireTestPlan();
        return testPlan.getRoots().stream()
                .flatMap(root -> testPlan.getDescendants(root).stream())
                .mapToInt(t -> t.getUniqueIdObject().getSegments().size())
                .max()
                .orElse(1);
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        //TODO: To support parallel execution, print out the full test result tree after full suite has completed.
    }

    @Override
    public void executionSkipped(TestIdentifier testIdentifier, String reason) {
        printSkipped(testIdentifier, reason);
    }

    @Override
    public void executionStarted(TestIdentifier testIdentifier) {
        if (isSingleRoot(testIdentifier)) {
            return;
        }

        if (testIdentifier.isContainer()) {
            println();
            printSubtestHeading(testIdentifier);

            indent();
            printTestCount(childrenCount(testIdentifier));
        }
    }

    @Override
    public void executionFinished(TestIdentifier testIdentifier, TestExecutionResult testExecutionResult) {
        if (isSingleRoot(testIdentifier)) {
            return;
        }


        if (testIdentifier.isContainer()) {
            dedent();
        }

        printTestResult(testIdentifier, testExecutionResult);
    }

    @Override
    public void reportingEntryPublished(TestIdentifier identifier, ReportEntry entry) {
        reportEntries.computeIfAbsent(identifier, _ -> new ArrayList<>()).add(entry);
    }

    @Override
    public void fileEntryPublished(TestIdentifier identifier, FileEntry file) {
        fileEntries.computeIfAbsent(identifier, _ -> new ArrayList<>()).add(file);
    }

    private Set<TestIdentifier> rootIdentifiers() {
        return requireTestPlan().getRoots();
    }

    private TestPlan requireTestPlan() {
        return Objects.requireNonNull(testPlan, "testPlan");
    }

    private boolean isSingleRoot(TestIdentifier testIdentifier) {
        var rootIdentifiers = rootIdentifiers();
        return rootIdentifiers.contains(testIdentifier) && rootIdentifiers.size() == 1;
    }

    private int childrenCount(TestIdentifier testIdentifier) {
        return requireTestPlan().getChildren(testIdentifier).size();
    }

    private void printTapVersion() {
        println(faint("TAP version 14"));
    }

    private void printTestCount(int count) {
        println(indentPrefix().append(bold("1.." + count)));
    }

    private void printSubtestHeading(TestIdentifier testIdentifier) {
        println(indentPrefix().append(faint("# Subtest: " + testIdentifier.getDisplayName())));
    }

    private void printTestResult(TestIdentifier testIdentifier, TestExecutionResult result) {
        switch (result.getStatus()) {
            case SUCCESSFUL -> printOk(testIdentifier, result);
            case ABORTED -> printSkipped(testIdentifier, result);
            case FAILED -> printNotOk(testIdentifier, result);
        }
    }

    private void printOk(TestIdentifier identifier, TestExecutionResult result) {
        println(indentPrefix().append(ok())
                .append(" ").append(String.valueOf(counter()))
                .append(faint(" - ")).append(identifier.getDisplayName()));

    }

    private void printSkipped(TestIdentifier identifier, TestExecutionResult result) {
        printSkipped(identifier, result.getThrowable().map(Throwable::getMessage).orElse("Disabled"));
    }

    private void printSkipped(TestIdentifier identifier, String reason) {
        println(indentPrefix().append(ok())
                .append(" ").append(String.valueOf(counter()))
                .append(faint(" - ")).append(identifier.getDisplayName())
                .append(" ").append(skipped(reason)));

    }

    private void printNotOk(TestIdentifier identifier, TestExecutionResult result) {
        println(indentPrefix().append(notOk())
                .append(" ").append(String.valueOf(counter()))
                .append(faint(" - ")).append(identifier.getDisplayName()));
        result.getThrowable().map(stackTraceFormatter::format).ifPresent(stacktrace -> {
            indent();
            println(indentPrefix().append(faint("---")));
            stacktrace.lines().forEach(line -> {
                var trimmed = line.trim();
                if (isExceptionHeader(trimmed, StackTraceFormatter.SUPPRESSED_CAPTION)) {
                    println(styledExceptionLine(line, StackTraceFormatter.SUPPRESSED_CAPTION));
                } else if (isExceptionHeader(trimmed, StackTraceFormatter.CAUSE_CAPTION)) {
                    println(styledExceptionLine(line, StackTraceFormatter.CAUSE_CAPTION));
                } else if (isExceptionHeader(trimmed, "")) {
                    println(styledExceptionLine(line, ""));
                } else if (trimmed.startsWith("...")) {
                    println(indentPrefix().style(RED).append(faint(line)));
                } else if (trimmed.startsWith("at ")) {
                    println(indentPrefix().style(RED).append(line));
                } else {
                    println(indentPrefix().style(RED).append(line));
                }
            });
            println(indentPrefix().append(faint("---")));
            dedent();
        });
    }

    private static boolean isExceptionHeader(String line, String caption) {
        int start = 0;
        if (!caption.isEmpty() && line.startsWith(caption)) {
            start = caption.length();
        }
        var end = line.indexOf(':', start);
        if (end < start) return false;

        var exceptionClassName = line.substring(start, end).trim();
        try {
            Class.forName(exceptionClassName);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private AttributedStringBuilder styledExceptionLine(String line, String caption) {
        var builder = indentPrefix();

        int wsEnd = 0;
        while (wsEnd < line.length() && Character.isWhitespace(line.charAt(wsEnd))) wsEnd++;
        builder.append(line.substring(0, wsEnd));

        builder.style(RED);

        // Print bold caption
        int start = wsEnd;
        if (!caption.isEmpty() && line.startsWith(caption, start)) {
            // Bold caption
            builder.append(bold(line.substring(start, caption.length())));
            start += caption.length();
            wsEnd = start;

            // whitespace, if any
            while (wsEnd < line.length() && Character.isWhitespace(line.charAt(wsEnd))) wsEnd++;
            if (start < wsEnd) {
                builder.append(line.substring(start, wsEnd));
                start = wsEnd;
            }
        }

        int end = line.indexOf(':', start);
        if (start < end) {
            builder.append(underline(line.substring(start, end)));
            start = end;
        }

        return builder.append(line.substring(start));
    }

    private AttributedStringBuilder indentPrefix() {
        if (indentLevel == 0) {
            return new AttributedStringBuilder();
        }

        return new AttributedStringBuilder().style(DEFAULT)
                .append(' ', indentLevel * INDENT_WIDTH);
    }

    private int counter() {
        return nextTestIndex.getAndIncrement(indentLevel);
    }

    private void indent() {
        indentLevel++;
        nextTestIndex.set(indentLevel, 1);
    }

    private void dedent() {
        indentLevel--;
    }

    private static AttributedCharSequence faint(String s) {
        return new AttributedString(s, FAINT);
    }

    private AttributedCharSequence bold(String s) {
        return new AttributedString(s, BOLD);
    }

    private AttributedCharSequence underline(String s) {
        return new AttributedString(s, UNDERLINE);
    }

    private AttributedCharSequence skipped(String reason) {
        return new AttributedString("# SKIP " + reason, SKIPPED);
    }

    private AttributedCharSequence notOk() {
        return new AttributedString("not ok", NOT_OK);
    }

    private AttributedCharSequence ok() {
        return new AttributedString("ok", OK);
    }

    private void println() {
        AttributedString.EMPTY.println(out);
    }

    private void println(AttributedCharSequence string) {
        string.println(out);
    }
}
