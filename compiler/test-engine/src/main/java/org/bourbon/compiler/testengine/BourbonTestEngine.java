package org.bourbon.compiler.testengine;

import org.junit.platform.engine.EngineDiscoveryRequest;
import org.junit.platform.engine.ExecutionRequest;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.TestEngine;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.hierarchical.HierarchicalTestEngine;

/// Bourbon compiler test engine.
///
/// Discovers and executed Bourbon compiler tests for different compiler pipeline stages.
public class BourbonTestEngine extends HierarchicalTestEngine<BourbonEngineExecutionContext> implements TestEngine {

    @Override public String getId() {
        return BourbonEngineTestDescriptor.ENGINE_ID;
    }

    @Override public TestDescriptor discover(EngineDiscoveryRequest discoveryRequest, UniqueId engineId) {
        return PhasedTestDiscovery.discoverAll(discoveryRequest, engineId);
    }

    @Override protected BourbonEngineExecutionContext createExecutionContext(ExecutionRequest request) {
        return new BourbonEngineExecutionContext(request);
    }

}
