package org.bourbon.compiler.testengine;

import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor;
import org.junit.platform.engine.support.hierarchical.Node;

import java.util.Optional;
import java.util.function.UnaryOperator;

public class PhaseTestDescriptor extends AbstractTestDescriptor implements Node<BourbonContext> {

    public static final String PHASE_SEGMENT_TYPE = "phase";
    public static final String TESTCASE_SEGMENT_TYPE = "test-case";

    public static final String SCANNER_PHASE_ID = "scanner";

    private final UnaryOperator<BourbonContext> contextCustomizer;

    public PhaseTestDescriptor(UniqueId uniqueId, UnaryOperator<BourbonContext> contextCustomizer) {
        super(uniqueId, phaseName(uniqueId));
        this.contextCustomizer = contextCustomizer;
    }

    @Override public Type getType() {
        return Type.CONTAINER;
    }

    @Override
    public BourbonContext prepare(BourbonContext context) {
        return contextCustomizer.apply(context);
    }

    private static String phaseName(UniqueId uniqueId) {
        var phaseName = phaseSegment(uniqueId)
                .map(UniqueId.Segment::getValue)
                .orElseThrow(() -> new IllegalArgumentException("Phase segment expected, but none found!"));

        return switch (phaseName) {
            case SCANNER_PHASE_ID -> "Scanner";
            default -> throw new IllegalStateException("Unrecognized phase: " + phaseName);
        };
    }

    public static Optional<UniqueId.Segment> phaseSegment(UniqueId uniqueId) {
        return findSegment(uniqueId, PHASE_SEGMENT_TYPE);
    }

    public static Optional<UniqueId.Segment> findSegment(UniqueId uniqueId, String secmentType) {
        return uniqueId.getSegments().stream().filter(s -> s.getType().equals(secmentType)).findFirst();
    }

    public static UniqueId phase(UniqueId parentId, String phaseName) {
        return parentId.append(PHASE_SEGMENT_TYPE, phaseName);
    }

    public static UniqueId testCase(UniqueId parentId, String phaseName) {
        return parentId.append(TESTCASE_SEGMENT_TYPE, phaseName);
    }
}
