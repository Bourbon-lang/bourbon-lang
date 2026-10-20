package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.testengine.ClasspathUtils;
import org.bourbon.compiler.testengine.PhaseTestDescriptor;
import org.bourbon.compiler.testengine.PhasedTestDiscovery;
import org.bourbon.compiler.util.Exceptions;
import org.junit.platform.commons.io.ResourceFilter;
import org.junit.platform.commons.logging.LoggerFactory;
import org.junit.platform.commons.util.ReflectionUtils;
import org.junit.platform.engine.DiscoverySelectorIdentifier;
import org.junit.platform.engine.EngineDiscoveryRequest;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.discovery.*;
import org.junit.platform.engine.support.descriptor.ClasspathResourceSource;
import org.junit.platform.engine.support.descriptor.FilePosition;
import org.junit.platform.engine.support.descriptor.FileSource;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import static java.util.stream.Collectors.joining;

public final class ScannerTestDiscovery implements PhasedTestDiscovery {

    @Override
    public TestDescriptor discover(EngineDiscoveryRequest discoveryRequest, UniqueId engineId) {
        var logger = LoggerFactory.getLogger(ScannerTestDiscovery.class);
        var phaseId = PhaseTestDescriptor.phase(engineId, PhaseTestDescriptor.SCANNER_PHASE_ID);
        var phaseDescriptor = new PhaseTestDescriptor(phaseId,
                context -> context.withCatalog(
                        b -> b.add(ScannerTestCaseParserError::scannerParserErrors)));

        var uniqueIdSelectors = discoveryRequest.getSelectorsByType(UniqueIdSelector.class);
        if (!uniqueIdSelectors.isEmpty()) {
            logger.debug(() -> "Found unique Id selectors: " + uniqueIdSelectors.stream()
                    .flatMap(uniqueIdSelector -> uniqueIdSelector.toIdentifier().stream())
                    .map(DiscoverySelectorIdentifier::toString)
                    .collect(joining(", ", "[", "]")));

            uniqueIdSelectors.stream()
                    .filter(id -> id.getUniqueId().hasPrefix(phaseId))
                    .flatMap(selector -> testDescriptorById(selector).stream())
                    .forEach(phaseDescriptor::addChild);

            return phaseDescriptor;
        }

        var fileSelectors = discoveryRequest.getSelectorsByType(FileSelector.class);
        if (!fileSelectors.isEmpty()) {
            logger.debug(() -> "Found resource selectors: " + fileSelectors.stream()
                    .flatMap(resourceSelector -> resourceSelector.toIdentifier().stream())
                    .map(DiscoverySelectorIdentifier::toString)
                    .collect(joining(", ", "[", "]")));

            fileSelectors.stream()
                    .map(FileSelector::getPath)
                    .filter(Files::isRegularFile)
                    .filter(this::isScannerResource)
                    .map(path -> createDescriptorForFile(phaseId, path.toFile()))
                    .forEach(phaseDescriptor::addChild);
            return phaseDescriptor;
        }

        var resourceSelectors = discoveryRequest.getSelectorsByType(ClasspathResourceSelector.class);
        if (!resourceSelectors.isEmpty()) {
            logger.debug(() -> "Found resource selectors: " + resourceSelectors.stream()
                    .flatMap(resourceSelector -> resourceSelector.toIdentifier().stream())
                    .map(DiscoverySelectorIdentifier::toString)
                    .collect(joining(", ", "[", "]")));

            resourceSelectors.stream()
                    .map(ClasspathResourceSelector::getClasspathResourceName)
                    .filter(ScannerTestDiscovery::isScannerResource)
                    .map(name -> createDescriptorForResource(phaseId, name))
                    .forEach(phaseDescriptor::addChild);
            return phaseDescriptor;
        }

        var scannerTestCaseFilter = ResourceFilter.of(r -> isScannerResource(r.getName()));
        var rootSelector = discoveryRequest.getSelectorsByType(ClasspathRootSelector.class);
        if (!rootSelector.isEmpty()) {
            logger.debug(() -> "Found Classpath root selectors: " + rootSelector.stream()
                    .flatMap(resourceSelector -> resourceSelector.toIdentifier().stream())
                    .map(DiscoverySelectorIdentifier::toString)
                    .collect(joining(", ", "[", "]")));

            rootSelector.stream()
                    .map(ClasspathRootSelector::getClasspathRoot)
                    .flatMap(uri -> ReflectionUtils.findAllResourcesInClasspathRoot(uri, scannerTestCaseFilter).stream())
                    .map(resource -> createDescriptorForResource(phaseId, resource.getName()))
                    .forEach(phaseDescriptor::addChild);
            return phaseDescriptor;
        }

        var directorySelectors = discoveryRequest.getSelectorsByType(DirectorySelector.class);
        if (!directorySelectors.isEmpty()) {
            logger.debug(() -> "Found directory selectors: " + directorySelectors.stream()
                    .flatMap(resourceSelector -> resourceSelector.toIdentifier().stream())
                    .map(DiscoverySelectorIdentifier::toString)
                    .collect(joining(", ", "[", "]")));

            directorySelectors.stream()
                    .map(DirectorySelector::getDirectory)
                    .filter(File::exists)
                    .flatMap(this::findScannerTestCasePaths)
                    .map(path -> createDescriptorForFile(phaseId, path))
                    .forEach(phaseDescriptor::addChild);

            return phaseDescriptor;
        }

        var classpathRoots = ClasspathUtils.getAllClasspathRoots();
        classpathRoots.stream()
                .flatMap(uri -> ReflectionUtils.findAllResourcesInClasspathRoot(uri, scannerTestCaseFilter).stream())
                .map(resource -> createDescriptorForResource(phaseId, resource.getName()))
                .forEach(phaseDescriptor::addChild);

        return phaseDescriptor;
    }


    private Stream<File> findScannerTestCasePaths(File dir) {
        try (var files = Files.walk(dir.toPath(), FileVisitOption.FOLLOW_LINKS)) {
            return files.filter(Files::isRegularFile)
                    .filter(this::isScannerResource)
                    .map(Path::toFile)
                    .toList().stream();
        } catch (IOException e) {
            throw Exceptions.sneakyThrow(e);
        }
    }

    private boolean isScannerResource(Path path) {
        var parent = path.getParent();
        if (parent != null && parent.endsWith("scanner")) {
            var name = path.getFileName().toString();
            return name.endsWith(".bourbon.txt") || name.endsWith(".bourbon.txt.disabled");
        }
        return false;
    }

    private static boolean isScannerResource(String name) {
        int lastSlashIndex = name.lastIndexOf('/');
        if (lastSlashIndex == -1) return false;
        int segmentStart = name.lastIndexOf('/', lastSlashIndex - 1) + 1;
        var segmentName = name.substring(segmentStart, lastSlashIndex);
        return segmentName.equals("scanner") && (name.endsWith(".bourbon.txt") || name.endsWith(".bourbon.txt" +
                ".disabled"));
    }

    private TestDescriptor createDescriptorForFile(UniqueId phaseId, File file) {
        var name = file.toString();
        var canonicalName = name.endsWith(".disabled")
                ? name.substring(0, name.length() - ".disabled".length())
                : name;

        var uniqueId = PhaseTestDescriptor.testCase(phaseId, canonicalName);

        return new ScannerTestCaseDescriptor(uniqueId, FileSource.from(file, FilePosition.from(1, 1)));
    }

    private TestDescriptor createDescriptorForResource(UniqueId phaseId, String name) {
        var canonicalName = name.endsWith(".disabled")
                ? name.substring(0, name.length() - ".disabled".length())
                : name;

        var uniqueId = PhaseTestDescriptor.testCase(phaseId, canonicalName);
        return new ScannerTestCaseDescriptor(uniqueId, ClasspathResourceSource.from(name, FilePosition.from(1, 1)));
    }

    private Optional<TestDescriptor> testDescriptorById(UniqueIdSelector selector) {
        var uniqueId = selector.getUniqueId();
        var isScannerPhaseId = PhaseTestDescriptor.phaseSegment(uniqueId)
                .map(UniqueId.Segment::getValue)
                .filter(PhaseTestDescriptor.SCANNER_PHASE_ID::equals)
                .isPresent();

        if (isScannerPhaseId) {
            return PhaseTestDescriptor.findSegment(uniqueId, PhaseTestDescriptor.TESTCASE_SEGMENT_TYPE)
                    .map(UniqueId.Segment::getValue)
                    .flatMap(resourceName -> toScannerTestCaseDescriptor(uniqueId, resourceName));
        }

        return Optional.empty();
    }

    private static Optional<ScannerTestCaseDescriptor> toScannerTestCaseDescriptor(UniqueId uniqueId,
                                                                                   String resourceName) {
        var cl = Thread.currentThread().getContextClassLoader();

        return Stream.of(resourceName, resourceName + ".disabled")
                .filter(name -> cl.getResource(name) != null)
                .map(name -> new ScannerTestCaseDescriptor(uniqueId, ClasspathResourceSource.from(name)))
                .findFirst();

    }

}
