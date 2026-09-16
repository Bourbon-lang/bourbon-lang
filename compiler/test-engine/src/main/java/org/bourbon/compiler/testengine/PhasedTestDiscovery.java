package org.bourbon.compiler.testengine;

import org.bourbon.compiler.testengine.scanner.ScannerTestDiscovery;
import org.junit.platform.engine.EngineDiscoveryRequest;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.EngineDescriptor;

public interface PhasedTestDiscovery {

    TestDescriptor discover(EngineDiscoveryRequest discoveryRequest, UniqueId engineId);

    static TestDescriptor discoverAll(EngineDiscoveryRequest discoveryRequest, UniqueId engineId) {
        var engineDescriptor = new EngineDescriptor(engineId, "Bourbon Compiler");

        var scannerDiscovery = new ScannerTestDiscovery();
        var scannerDescriptor = scannerDiscovery.discover(discoveryRequest, engineId);
        if (!scannerDescriptor.getChildren().isEmpty()) {
            engineDescriptor.addChild(scannerDescriptor);
        }

        return engineDescriptor;
    }

}
