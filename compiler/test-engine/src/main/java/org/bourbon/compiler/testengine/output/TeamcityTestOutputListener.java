package org.bourbon.compiler.testengine.output;

import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.reporting.FileEntry;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.opentest4j.AssertionFailedError;

import java.io.PrintWriter;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class TeamcityTestOutputListener implements TestExecutionListener, TeamcityServiceMessageComponents {
    private final PrintWriter out;
    private final Clock clock;
    private final StackTraceFormatter stackTraceFormatter;

    private final ConcurrentHashMap<String, Instant> startTime = new ConcurrentHashMap<>();
    private final AtomicInteger counter = new AtomicInteger(1);
    private final Map<String, Integer> nodeIds = new ConcurrentHashMap<>();

    public TeamcityTestOutputListener(PrintWriter out, StackTraceFormatter stackTraceFormatter) {
        this(out, stackTraceFormatter, Clock.systemUTC());
    }

    public TeamcityTestOutputListener(PrintWriter out, StackTraceFormatter stackTraceFormatter, Clock clock) {
        this.out = out;
        this.clock = clock;
        this.stackTraceFormatter = stackTraceFormatter;
    }

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        enteredMatrix();

        var testCount = testPlan.countTestIdentifiers(TestIdentifier::isTest);
        testCount(testCount);
    }

    private void enteredMatrix() {
        var serviceMessage = serviceMessage();
        serviceMessage.add("enteredTheMatrix");
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    private void testCount(long testCount) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testCount");
        serviceMessage.add("count='%d'".formatted(testCount));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    @Override
    public void executionStarted(TestIdentifier identifier) {
        var timestamp = clock.instant();
        startTime.put(identifier.getUniqueId(), timestamp);

        var serviceMessage = serviceMessage();
        serviceMessage.add(identifier.isContainer() ? "testSuiteStarted" : "testStarted");
        serviceMessage.add(name(identifier.getDisplayName()));
        if (identifier.isTest()) {
            serviceMessage.add("captureStandardOutput='true'");
            identifier.getSource()
                    .map(this::locationHint)
                    .ifPresent(location -> serviceMessage.add(locationHint(location)));
        }

        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    @Override
    public void executionSkipped(TestIdentifier identifier, String reason) {
        executionStarted(identifier);

        var serviceMessage = serviceMessage();
        serviceMessage.add("testIgnored");
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add(message(reason));

        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());

        executionFinished(identifier, TestExecutionResult.aborted(null));
    }

    @Override
    public void reportingEntryPublished(TestIdentifier identifier, ReportEntry entry) {
        var map = new HashMap<>(entry.getKeyValuePairs());
        var stderr = map.remove("stderr");
        var stdout = map.remove("stdout");

        map.forEach((key, value) -> reportTestMetadata(identifier, key, value));
        if (stdout != null) {
            reportTestStdout(identifier, stdout);
        }
        if (stderr != null) {
            reportTestStderr(identifier, stderr);
        }
    }

    @Override
    public void fileEntryPublished(TestIdentifier identifier, FileEntry file) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testMetadata");
        serviceMessage.add(testName(identifier.getDisplayName()));
        serviceMessage.add(type(getArtifactType(file)));
        serviceMessage.add(value(getArtifactValue(file)));

        serviceMessage.add(nodeId(identifier));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    private void reportTestMetadata(TestIdentifier identifier, String key, String value) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testMetadata");
        serviceMessage.add(testName(identifier.getDisplayName()));
        serviceMessage.add(value(value));
        serviceMessage.add(name(key));

        serviceMessage.add(nodeId(identifier));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    private void reportTestStdout(TestIdentifier identifier, String stdout) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testStdOut");
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add(out(stdout));

        serviceMessage.add(nodeId(identifier));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    private void reportTestStderr(TestIdentifier identifier, String stderr) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testStdErr");
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add(out(stderr));

        serviceMessage.add(nodeId(identifier));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    private void testFailed(int nodeId, String displayName, Throwable throwable) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testFailed");
        serviceMessage.add(name(displayName));
        serviceMessage.add(message(throwable.getMessage()));
        if (throwable instanceof AssertionFailedError assertionFailed) {
            if (assertionFailed.isActualDefined() || assertionFailed.isExpectedDefined()) {
                serviceMessage.add(type("comparisonFailure"));
                if (assertionFailed.isActualDefined()) {
                    serviceMessage.add(actual(assertionFailed.getActual()));
                }
                if (assertionFailed.isExpectedDefined()) {
                    serviceMessage.add(expected(assertionFailed.getExpected()));
                }
            }
        }
        serviceMessage.add(details(formatStackTrace(throwable)));

        serviceMessage.add(nodeId(nodeId));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    @Override
    public void executionFinished(TestIdentifier identifier, TestExecutionResult result) {
        var timestamp = clock.instant();
        var startedAt = startTime.remove(identifier.getUniqueId());
        var displayName = identifier.getDisplayName();
        int nodeId = getNodeId(identifier.getUniqueId());

        if (result.getStatus() == TestExecutionResult.Status.FAILED) {
            result.getThrowable().ifPresent(throwable -> testFailed(nodeId, displayName, throwable));
        }

        var serviceMessage = serviceMessage();
        serviceMessage.add(identifier.isContainer() ? "testSuiteFinished" : "testFinished");
        if (identifier.isTest()) {
            serviceMessage.add(duration(startedAt.until(timestamp).toMillis()));
        }
        serviceMessage.add(name(displayName));

        serviceMessage.add(nodeId(nodeId));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(clock.instant()));

        println(serviceMessage.toString());
    }

    private Integer getNodeId(String uniqueId) {
        return nodeIds.computeIfAbsent(uniqueId, _ -> counter.getAndIncrement());
    }

    private Optional<Integer> getParentNodeId(Optional<String> parentId) {
        return parentId.map(this::getNodeId);
    }

    private String toArtifactType(String mediaType) {
        var index = mediaType.indexOf('/');
        var type = index > 0 ? mediaType.substring(0, index) : mediaType;
        return switch (type) {
            case "image", "video" -> type;
            default -> "artifact";
        };
    }

    private String getArtifactType(FileEntry file) {
        return file.getMediaType().map(this::toArtifactType).orElse("artifact");
    }

    private static String getArtifactValue(FileEntry file) {
        return file.getPath().toUri().toString();
    }

    private CharSequence nodeId(TestIdentifier identifier) {
        return nodeId(getNodeId(identifier.getUniqueId()));
    }

    private Optional<Integer> parentNodeId(TestIdentifier identifier) {
        return getParentNodeId(identifier.getParentId());
    }

    String formatStackTrace(Throwable throwable) {
        return stackTraceFormatter.format(throwable);
    }

    private static StringJoiner serviceMessage() {
        return new StringJoiner(" ", "##teamcity[", "]");
    }

    private void println(String string) {
        out.println(string);
    }
}
