package org.bourbon.compiler.testengine;

import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.EngineDescriptor;
import org.junit.platform.engine.support.hierarchical.Node;

public class BourbonEngineTestDescriptor extends EngineDescriptor implements Node<BourbonEngineExecutionContext> {
    public static final String ENGINE_ID = "bourbon-compiler";

    public BourbonEngineTestDescriptor(UniqueId uniqueId) {
        super(uniqueId, "Bourbon Compiler");
    }

}
