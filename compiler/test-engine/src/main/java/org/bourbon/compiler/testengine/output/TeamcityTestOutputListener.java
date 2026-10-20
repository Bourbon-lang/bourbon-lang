package org.bourbon.compiler.testengine.output;

import org.jspecify.annotations.Nullable;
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
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class TeamcityTestOutputListener implements TestExecutionListener, TeamcityServiceMessageComponents {
    private final PrintWriter out;
    private final Clock clock;
    private final StackTraceFormatter stackTraceFormatter;

    private final ConcurrentHashMap<String, Instant> startTime = new ConcurrentHashMap<>();
    private final AtomicInteger counter = new AtomicInteger(1);
    private final Map<String, Integer> nodeIds = new ConcurrentHashMap<>();

    private final Map<String, TestIdentifier> pendingHybrid = new ConcurrentHashMap<>();
    private final Map<String, List<Runnable>> pendingEvents = new ConcurrentHashMap<>();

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
    public void dynamicTestRegistered(TestIdentifier testIdentifier) {
        testIdentifier.getParentId().ifPresent(parentId -> {
            var parent = pendingHybrid.remove(parentId);
            if (parent != null) {
                emitSuiteStarted(parent);
                flushPendingEvents(parentId);
            }
        });
    }

    @Override
    public void executionStarted(TestIdentifier identifier) {
        var timestamp = clock.instant();
        startTime.put(identifier.getUniqueId(), timestamp);

        if (isHybrid(identifier)) {
            pendingHybrid.put(identifier.getUniqueId(), identifier);
            return;
        }

        if (identifier.isContainer()) {
            emitSuiteStarted(identifier);
        } else {
            emitTestStarted(identifier);
        }
    }

    @Override
    public void executionSkipped(TestIdentifier identifier, String reason) {
        if (!identifier.isTest()) {
            return;
        }

        var now = clock.instant();
        emitTestStarted(identifier);

        var serviceMessage = serviceMessage();
        serviceMessage.add("testIgnored");
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add(message(reason));
        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(now));
        println(serviceMessage.toString());

        emitTestFinished(identifier, now, now);
    }

    @Override
    public void reportingEntryPublished(TestIdentifier identifier, ReportEntry entry) {
        var uniqueId = identifier.getUniqueId();
        if (pendingHybrid.containsKey(uniqueId)) {
            pendingEvents.computeIfAbsent(uniqueId, _ -> Collections.synchronizedList(new ArrayList<>()))
                    .add(() -> emitReportEntry(identifier, entry));
            return;
        }
        emitReportEntry(identifier, entry);
    }

    @Override
    public void fileEntryPublished(TestIdentifier identifier, FileEntry file) {
        var uniqueId = identifier.getUniqueId();
        if (pendingHybrid.containsKey(uniqueId)) {
            pendingEvents.computeIfAbsent(uniqueId, _ -> Collections.synchronizedList(new ArrayList<>()))
                    .add(() -> emitFileEntry(identifier, file));
            return;
        }
        emitFileEntry(identifier, file);
    }

    private void emitReportEntry(TestIdentifier identifier, ReportEntry entry) {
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

    private void emitFileEntry(TestIdentifier identifier, FileEntry file) {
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
            var actual = assertionFailed.getActual();
            var expected = assertionFailed.getExpected();
            if (actual != null || expected != null) {
                serviceMessage.add(type("comparisonFailure"));
                if (actual != null) {
                    serviceMessage.add(actual(actual));
                }
                if (expected != null) {
                    serviceMessage.add(expected(expected));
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
        var uniqueId = identifier.getUniqueId();
        var startedAt = startTime.remove(uniqueId);
        var hybrid = pendingHybrid.remove(uniqueId);

        if (hybrid != null) {
            // Zero dynamic children registered (empty input or parse failure) -> leaf test
            emitTestStarted(hybrid);
            flushPendingEvents(uniqueId);
            if (result.getStatus() == TestExecutionResult.Status.FAILED) {
                result.getThrowable().ifPresent(t -> testFailed(getNodeId(uniqueId), hybrid.getDisplayName(), t));
            }
            emitTestFinished(hybrid, startedAt, timestamp);
            return;
        }

        if (identifier.isContainer()) {
            emitSuiteFinished(identifier, timestamp);
        } else {
            if (result.getStatus() == TestExecutionResult.Status.FAILED) {
                result.getThrowable().ifPresent(t -> testFailed(getNodeId(uniqueId), identifier.getDisplayName(), t));
            }
            emitTestFinished(identifier, startedAt, timestamp);
        }
    }

    private void emitSuiteStarted(TestIdentifier identifier) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testSuiteStarted");
        serviceMessage.add(name(identifier.getDisplayName()));
        identifier.getSource()
                .map(this::locationHint)
                .ifPresent(location -> serviceMessage.add(locationHint(location)));
        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(clock.instant()));
        println(serviceMessage.toString());
    }

    private void emitTestStarted(TestIdentifier identifier) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testStarted");
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add("captureStandardOutput='true'");
        identifier.getSource()
                .map(this::locationHint)
                .ifPresent(location -> serviceMessage.add(locationHint(location)));
        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(clock.instant()));
        println(serviceMessage.toString());
    }

    private void emitSuiteFinished(TestIdentifier identifier, Instant timestamp) {
        var serviceMessage = serviceMessage();
        serviceMessage.add("testSuiteFinished");
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(timestamp));
        println(serviceMessage.toString());
    }

    private void emitTestFinished(TestIdentifier identifier, @Nullable Instant startedAt, Instant timestamp) {
        var duration = startedAt != null ? startedAt.until(timestamp).toMillis() : 0L;
        var serviceMessage = serviceMessage();
        serviceMessage.add("testFinished");
        serviceMessage.add(duration(duration));
        serviceMessage.add(name(identifier.getDisplayName()));
        serviceMessage.add(nodeId(identifier));
        parentNodeId(identifier).ifPresent(id -> serviceMessage.add(parentNodeId(id)));
        serviceMessage.add(timestamp(timestamp));
        println(serviceMessage.toString());
    }

    private void flushPendingEvents(String uniqueId) {
        var events = pendingEvents.remove(uniqueId);
        if (events != null) {
            events.forEach(Runnable::run);
        }
    }

    private static boolean isHybrid(TestIdentifier id) {
        return id.isContainer() && id.isTest();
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
