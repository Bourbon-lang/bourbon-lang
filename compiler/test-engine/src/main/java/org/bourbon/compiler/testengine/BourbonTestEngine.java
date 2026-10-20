package org.bourbon.compiler.testengine;

import org.junit.platform.engine.*;
import org.junit.platform.engine.support.hierarchical.HierarchicalTestEngine;

/// Bourbon compiler test engine.
///
/// Discovers and executed Bourbon compiler tests for different compiler pipeline stages.
public class BourbonTestEngine extends HierarchicalTestEngine<BourbonContext> implements TestEngine {

    @Override public String getId() {
        return BourbonEngineTestDescriptor.ENGINE_ID;
    }

    @Override public TestDescriptor discover(EngineDiscoveryRequest discoveryRequest, UniqueId engineId) {
        return PhasedTestDiscovery.discoverAll(discoveryRequest, engineId);
    }

    @Override protected BourbonContext createExecutionContext(ExecutionRequest request) {
        return BourbonContext.rootOf(request);
    }

}
