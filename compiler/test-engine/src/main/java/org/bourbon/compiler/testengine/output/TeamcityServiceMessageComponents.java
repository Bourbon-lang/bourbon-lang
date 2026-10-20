package org.bourbon.compiler.testengine.output;

import org.jspecify.annotations.Nullable;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.support.descriptor.ClasspathResourceSource;
import org.junit.platform.engine.support.descriptor.FilePosition;
import org.junit.platform.engine.support.descriptor.FileSource;
import org.junit.platform.engine.support.descriptor.UriSource;
import org.opentest4j.ValueWrapper;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public interface TeamcityServiceMessageComponents {
    DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ")
            .withZone(ZoneId.systemDefault());


    static String escape(@Nullable String text) {
        if (text == null) return "";
        return text.replace("|", "||")
                .replace("'", "|'")
                .replace("\n", "|n")
                .replace("\r", "|r")
                .replace("[", "|[")
                .replace("]", "|]");
    }

    static String getPositionArgs(FilePosition pos) {
        return ":" + pos.getLine() + pos.getColumn().map(col -> ":" + col).orElse("");
    }

    default CharSequence name(String name) {
        return "name='%s'".formatted(escape(name));
    }

    default CharSequence testName(String name) {
        return "testName='%s'".formatted(escape(name));
    }

    default CharSequence nodeId(int nodeId) {
        return "nodeId='%d'".formatted(nodeId);
    }

    default CharSequence parentNodeId(int nodeId) {
        return "parentNodeId='%d'".formatted(nodeId);
    }

    default CharSequence locationHint(String location) {
        return "locationHint='%s'".formatted(escape(location));
    }

    default CharSequence message(@Nullable String reason) {
        return "message='%s'".formatted(escape(reason));
    }

    default CharSequence details(String details) {
        return "details='%s'".formatted(escape(details));
    }

    default CharSequence type(String type) {
        return "type='%s'".formatted(escape(type));
    }

    default CharSequence actual(ValueWrapper actual) {
        return "actual='%s'".formatted(escape(actual.getStringRepresentation()));
    }

    default CharSequence expected(ValueWrapper expected) {
        return "expected='%s'".formatted(escape(expected.getStringRepresentation()));
    }

    default CharSequence duration(long duration) {
        return "duration='%s'".formatted(duration);
    }

    default CharSequence out(String out) {
        return "out='%s'".formatted(escape(out));
    }

    default CharSequence value(String value) {
        return "value='%s'".formatted(escape(value));
    }

    default CharSequence timestamp(Instant timestamp) {
        return "timestamp='%s'".formatted(TIMESTAMP_FORMATTER.format(timestamp));
    }

    @Nullable
    default String locationHint(TestSource source) {
        return switch (source) {
            case FileSource fs -> locationHint(fs);
            case ClasspathResourceSource cs -> locationHint(cs);
            case UriSource us -> us.getUri().toString();
            default -> null;
        };
    }

    default String locationHint(ClasspathResourceSource cs) {
        var uri = "classpath:/" + cs.getClasspathResourceName();
        return cs.getPosition()
                .map(pos -> uri + getPositionArgs(pos))
                .orElse(uri);
    }

    default String locationHint(FileSource fs) {
        var uri = "file://" + fs.getFile().getAbsolutePath();
        return fs.getPosition()
                .map(pos -> uri + getPositionArgs(pos))
                .orElse(uri);
    }
}
