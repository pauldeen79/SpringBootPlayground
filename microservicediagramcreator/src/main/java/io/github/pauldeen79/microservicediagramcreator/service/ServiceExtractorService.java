package io.github.pauldeen79.microservicediagramcreator.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ServiceExtractorService {

    private final HelmChartParserService helmChartParserService;

    public List<io.github.pauldeen79.microservicediagramcreator.model.Service> findAll(String path) {
        Path directory = Path.of(path);
        try (Stream<Path> children = Files.list(directory)) {
            return children.filter(Files::isDirectory)
                    .sorted()
                    .flatMap(chartDirectory -> helmChartParserService.parseServiceName(chartDirectory)
                            .stream()
                            .map(name -> helmChartParserService.parseService(chartDirectory, name)))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not scan service directory: " + directory, e);
        }
    }
}
