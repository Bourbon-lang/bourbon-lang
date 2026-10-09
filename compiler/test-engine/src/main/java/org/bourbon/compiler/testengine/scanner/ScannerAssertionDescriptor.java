package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.testengine.BourbonEngineExecutionContext;
import org.bourbon.compiler.util.Exceptions;
import org.junit.jupiter.api.function.Executable;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor;
import org.junit.platform.engine.support.hierarchical.Node;

public class ScannerAssertionDescriptor extends AbstractTestDescriptor
        implements Node<BourbonEngineExecutionContext> {

    private final Executable assertion;

    public ScannerAssertionDescriptor(UniqueId uniqueId, String displayName,
                                      TestSource source, Executable assertion) {
        super(uniqueId, displayName, source);
        this.assertion = assertion;
    }

    @Override
    public ExecutionMode getExecutionMode() {
        return ExecutionMode.SAME_THREAD;
    }

    @Override
    public Type getType() {
        return Type.TEST;
    }

    @Override
    public BourbonEngineExecutionContext execute(BourbonEngineExecutionContext context, DynamicTestExecutor dynamicTestExecutor) throws Exception {
        try {
            assertion.execute();
        } catch (Throwable t) {
            throw Exceptions.sneakyThrow(t);
        }
        return context;
    }
}
