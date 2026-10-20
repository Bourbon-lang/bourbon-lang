package org.bourbon.compiler.testengine;

import org.bourbon.compiler.Sources;
import org.bourbon.compiler.diagnostic.code.Catalog;
import org.junit.platform.engine.ConfigurationParameters;
import org.junit.platform.engine.ExecutionRequest;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.reporting.ReportEntry;
import org.junit.platform.engine.support.hierarchical.EngineExecutionContext;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public record BourbonContext(
        ExecutionRequest executionRequest,
        Configuration configuration,
        Sources.Handler sources,
        List<Consumer<Catalog.CatalogBuilder>> catalogCustomizers
) implements EngineExecutionContext {

    public record Configuration(boolean generateAssertions) {

        static Configuration from(ConfigurationParameters parameters) {
            var generateAssertions = parameters.get(SystemProperty.BOURBON_TEST_GENERATE_ASSERTIONS)
                    .map(Env::parseBoolean)
                    .orElseGet(Env::isGenerateAssertionsEnabled);

            return new Configuration(generateAssertions);
        }
    }

    public static BourbonContext rootOf(ExecutionRequest request) {
        var configuration = Configuration.from(request.getConfigurationParameters());
        return new BourbonContext(request, configuration, Sources.of(), List.of());
    }

    public BourbonContext withCatalog(Consumer<Catalog.CatalogBuilder> customizer) {
        var next = new ArrayList<>(catalogCustomizers);
        next.add(customizer);
        return new BourbonContext(executionRequest, configuration, Sources.of(sources), List.copyOf(next));
    }

    public BourbonContext withSources(Sources.Handler sources) {
        return new BourbonContext(executionRequest, configuration, Sources.of(sources), catalogCustomizers);
    }

    public Catalog.Handler buildCatalog() {
        var builder = Catalog.compilerErrorCodes();
        catalogCustomizers.forEach(c -> c.accept(builder));
        return builder.build();
    }

    public void publishOutput(TestDescriptor descriptor, ByteArrayOutputStream stdout, ByteArrayOutputStream stderr) {
        var entries = new HashMap<String, String>();
        if (stdout.size() > 0) {
            entries.put("stdout", stdout.toString(StandardCharsets.UTF_8));
        }
        if (stderr.size() > 0) {
            entries.put("stderr", stderr.toString(StandardCharsets.UTF_8));
        }
        if (!entries.isEmpty()) {
            executionRequest.getEngineExecutionListener()
                    .reportingEntryPublished(descriptor, ReportEntry.from(Map.copyOf(entries)));
        }
    }
}