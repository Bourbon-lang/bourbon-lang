package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.testengine.output.StackTraceFormatter;
import org.jspecify.annotations.Nullable;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.*;
import java.util.function.Predicate;

import static org.bourbon.compiler.testengine.scanner.ScannerTestCaseStackTraceFormatter.ExceptionNode.Kind.*;

public class ScannerTestCaseStackTraceFormatter implements StackTraceFormatter {
    @Override
    public String format(Throwable throwable) {
        var causalChain = getCausalChain(throwable);
        var stackFrames = getStackFrames(causalChain);

        var out = new StringWriter();
        try (var writer = new PrintWriter(out)) {
            var printer = new PrintStackTrace(writer);
            printer.printStackTrace(causalChain, stackFrames);
        }

        return out.toString();
    }

    record PrintStackTrace(PrintWriter out) {
        void printStackTrace(List<ExceptionNode> causalChain, List<StackFrame> stackFrames) {
            int n = 0;
            while (n < causalChain.size()) {
                var e = causalChain.get(n);
                var indent = "\t".repeat(e.depth());
                switch (e.kind()) {
                    case ROOT ->  out.println(e.throwable());
                    case SUPPRESSED ->  out.println(indent + SUPPRESSED_CAPTION + e.throwable());
                    case CAUSED_BY -> out.println(indent + CAUSE_CAPTION + e.throwable());
                    case CIRCULAR_REFERENCE -> {
                        out.println(indent + "[CIRCULAR REFERENCE: " + e.throwable() + "]");
                        n++;
                        continue;
                    }
                }

                var it = stackFrames.listIterator();
                while (it.hasNext()) {
                    var frame = it.next();
                    if (!frame.hasCausalChain(n)) {
                        continue;
                    }

                    if (frame.noise() != null) {
                        var noise = frame.noise();
                        int noiseCount = 1;
                        var firstFrame = frame;
                        while (it.hasNext()) {
                            frame = it.next();
                            if (!frame.hasCausalChain(n)) {
                                continue;
                            }

                            if (frame.hasCommonFrameWithParent(n, e.parentId()) || frame.noise() != noise) {
                                frame = it.previous();
                                break;
                            }

                            noiseCount++;
                        }

                        if (noiseCount == 1) {
                            out.println(indent + "\tat " + firstFrame.stackTraceelement());
                        } else {
                            out.printf("%s\t... %d %s frames omitted ...%n", indent, noiseCount, noise.message());
                        }
                        continue;
                    }

                    if (frame.hasCommonFrameWithParent(n, e.parentId())) {
                        int count = 1;
                        while (it.hasNext()) {
                            frame = it.next();
                            if (!frame.hasCausalChain(n)) {
                                continue;
                            }

                            if (!frame.hasCommonFrameWithParent(n, e.parentId())) {
                                break;
                            }
                            count++;
                        }
                        out.println(indent + "\t... " + count + " more");
                        break;
                    }

                    out.println(indent + "\tat " + frame.stackTraceelement());
                }
                n++;
            }
        }
    }

    private List<StackFrame> getStackFrames(List<ExceptionNode> causalChain) {
        var stackFrames = new ArrayList<StackFrame>();

        var causalChainLength = causalChain.size();

        var index = new int[causalChainLength];
        var elements = new StackTraceElement[causalChainLength][];

        for (int n = 0; n < causalChainLength; n++) {
            var node = causalChain.get(n);
            if (node.is(CIRCULAR_REFERENCE)) {
                index[n] = -1;
            } else {
                var t = node.throwable();
                var stackTrace = t.getStackTrace();
                elements[n] = stackTrace;

                var i = stackTrace.length - 1;
                index[n] = i;
            }
        }

        while (Arrays.stream(index).anyMatch(i -> i >= 0)) {
            var stackRow = new StackTraceElement[causalChainLength];
            for (int n = 0; n < causalChainLength; n++) {
                int i = index[n];
                if (i >= 0) {
                    stackRow[n] = elements[n][i];
                    index[n] -= 1;
                }
            }

            var frames = new ArrayList<StackFrame>();
            for (int n = 0; n < causalChainLength; n++) {
                var element = stackRow[n];
                if (element == null) continue;

                var frame = frames.stream()
                        .filter(f -> f.stackTraceelement.equals(element))
                        .findFirst()
                        .orElse(new StackFrame(element));

                frame.causalChainIndexes.set(n);
                if (frame.causalChainIndexes.cardinality() == 1) {
                    frames.add(frame);
                }
            }

            stackFrames.addAll(frames);
        }

        var frozen = stackFrames.stream()
                .map(NoiseCategory::apply)
                .map(StackFrame::freeze)
                .toList();

        return List.copyOf(frozen.reversed());
    }

    private List<ExceptionNode> getCausalChain(Throwable throwable) {
        return new CausalChainCollector().collect(throwable).causalChain();
    }

    record CausalChainCollector(List<ExceptionNode> causalChain) {
        CausalChainCollector() {
            this(new ArrayList<>());
        }

        CausalChainCollector collect(Throwable throwable) {
            return collect(ROOT, throwable, -1, Collections.newSetFromMap(new IdentityHashMap<>()));
        }

        private CausalChainCollector collect(ExceptionNode.Kind kind, Throwable throwable, int parentId, Set<Object> dejaVu) {
            int depth = switch (kind) {
                case ROOT -> 0;
                case CAUSED_BY, CIRCULAR_REFERENCE -> causalChain.get(parentId).depth();
                case SUPPRESSED -> causalChain.get(parentId).depth() + 1;
            };

            int id = causalChain.size();
            if (!dejaVu.add(throwable)) {
                causalChain.add(ExceptionNode.circularReference(throwable, parentId, depth));
                return this;
            }

            causalChain.add(new ExceptionNode(kind, throwable, parentId, depth));
            for (var suppressed : throwable.getSuppressed()) {
                collect(SUPPRESSED, suppressed, id, dejaVu);
            }

            if (throwable.getCause() != null) {
                collect(CAUSED_BY, throwable.getCause(), id, dejaVu);
            }

            return this;
        }

        public List<ExceptionNode> causalChain() {
            return List.copyOf(causalChain);
        }
    }


    record ExceptionNode(Kind kind, Throwable throwable, int parentId, int depth) {
        enum Kind {ROOT, SUPPRESSED, CAUSED_BY, CIRCULAR_REFERENCE}

        public boolean is(Kind kind) {
            return kind == this.kind;
        }

        static ExceptionNode root(Throwable throwable) {
            return new ExceptionNode(Kind.ROOT, throwable, -1, 0);
        }
        static ExceptionNode suppressed(Throwable throwable, int parentIndex, int depth) {
            return new ExceptionNode(Kind.SUPPRESSED, throwable, parentIndex, depth);
        }
        static ExceptionNode causedBy(Throwable throwable, int parentIndex, int depth) {
            return new ExceptionNode(Kind.CAUSED_BY, throwable, parentIndex, depth);
        }
        static ExceptionNode circularReference(Throwable throwable, int parentIndex, int depth) {
            return new ExceptionNode(CIRCULAR_REFERENCE, throwable, parentIndex, depth);
        }
    }

    record StackFrame(
            StackTraceElement stackTraceelement,
            BitSet causalChainIndexes,
            @Nullable NoiseCategory noise) {

        public StackFrame(StackTraceElement stackTraceelement) {
            this(stackTraceelement, new BitSet(), null);
        }

        public StackFrame with(NoiseCategory noise) {
            return new StackFrame(stackTraceelement, causalChainIndexes, noise);
        }

        public StackFrame freeze() {
            return new StackFrame(stackTraceelement, (BitSet) causalChainIndexes.clone(), noise);
        }

        public boolean hasCausalChain(int index) {
            return causalChainIndexes.get(index);
        }

        public boolean hasCommonFrameWithParent(int index, int parentIndex) {
            return parentIndex >= 0 && causalChainIndexes.get(parentIndex) && causalChainIndexes.get(index);
        }
    }

    enum NoiseCategory implements Predicate<StackTraceElement> {
        ASSERTION_BOILERPLATE("assertion framework"),
        TEST_RUNNER("test runner"),
        JVM_INTERNALS("JVM internal"),
        EFFECT_DISPATCH("effect dispatch");

        private final String message;

        NoiseCategory(String message) {
            this.message = message;
        }

        public String message() {
            return message;
        }

        @Override
        public boolean test(StackTraceElement element) {
            return switch (this) {
                case ASSERTION_BOILERPLATE ->
                        element.getClassName().startsWith("org.opentest4j.");
                case TEST_RUNNER ->
                        element.getClassName().startsWith("org.junit.platform.");
                case JVM_INTERNALS ->
                        element.getClassName().startsWith("java.")
                        || element.getClassName().startsWith("jdk.internal.");
                case EFFECT_DISPATCH ->
                        element.getClassName().startsWith("org.bourbon.compiler.effects.")
                        && !element.getClassName().startsWith("org.bourbon.compiler.effects.io.");
            };
        }

        @Override
        public String toString() {
            return message();
        }

        public static StackFrame apply(StackFrame frame) {
            for (NoiseCategory category : NoiseCategory.values()) {
                if (category.test(frame.stackTraceelement())) {
                    return frame.with(category);
                }
            }
            return frame;
        }
    }
}
