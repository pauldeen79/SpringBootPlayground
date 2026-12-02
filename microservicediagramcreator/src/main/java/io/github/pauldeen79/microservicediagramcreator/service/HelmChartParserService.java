package io.github.pauldeen79.microservicediagramcreator.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import io.github.pauldeen79.microservicediagramcreator.config.MicroserviceDiagramCreatorProperties;
import io.github.pauldeen79.microservicediagramcreator.model.DatabaseType;
import io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceDatabase;
import io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceTopic;
import io.github.pauldeen79.microservicediagramcreator.model.chart.EnvironmentValues;
import io.github.pauldeen79.microservicediagramcreator.model.chart.HelmChart;
import io.github.pauldeen79.microservicediagramcreator.model.chart.Values;
import io.github.pauldeen79.microservicediagramcreator.model.chart.EnvironmentValues.ApplicationConfig;
import io.github.pauldeen79.microservicediagramcreator.model.chart.EnvironmentValues.Datasource;
import io.github.pauldeen79.microservicediagramcreator.model.chart.EnvironmentValues.Spring;
import io.github.pauldeen79.microservicediagramcreator.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

@Service
@RequiredArgsConstructor
public class HelmChartParserService {

    private final YAMLMapper yamlMapper;
    private final MicroserviceDiagramCreatorProperties properties;
    private final KafkaTopicScannerService kafkaTopicScannerService;

    public io.github.pauldeen79.microservicediagramcreator.model.Service parseService(Path chartDirectory, String name) {
        List<io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceRestClient> restClients =
                parseReferencedEnvironmentConfigMaps(chartDirectory).stream()
                        .flatMap(configMap -> configMap.data().values().stream())
                        .map(applicationConfig -> applicationConfig.company()) // NOSONAR
                        .filter(Objects::nonNull)
                        .flatMap(HelmChartParserService::restClientNames)
                        .distinct()
                        .map(io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceRestClient::new)
                        .toList();

        List<io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceDatabase> databases =
                new ArrayList<>(parseReferencedEnvironmentConfigMaps(chartDirectory).stream()
                        .flatMap(configMap -> configMap.data().values().stream())
                        .filter(Objects::nonNull)
                        .flatMap(HelmChartParserService::databases)
                        .distinct()
                        .toList());

        List<ServiceTopic> topics = parseTopics(chartDirectory);
        parseSybaseDatabase(chartDirectory).ifPresent(databases::add);

        return new io.github.pauldeen79.microservicediagramcreator.model.Service(
                name, StringUtils.toAlias(name), topics, databases, restClients);
    }

    private static Stream<String> restClientNames(EnvironmentValues.@Nullable CompanyConfig company) {
        if (company == null) {
            return Stream.empty();
        }
        Map<String, EnvironmentValues.RestClient> webRestClients = company.webRestClients();
        return webRestClients == null ? Stream.empty() : webRestClients.keySet().stream();
    }

    private static Stream<ServiceDatabase> databases(ApplicationConfig applicationConfig) {
        @Nullable Spring spring = applicationConfig.spring();
        if (spring == null || spring.datasource() == null) {
            return Stream.empty();
        }
        return Stream.of(mapServiceDatabase(spring.datasource()));
    }

    private static ServiceDatabase mapServiceDatabase(Datasource datasource) {
        String url = datasource.url();
        if (url == null || url.isBlank() || url.lastIndexOf('/') < 0
                || url.substring(url.lastIndexOf('/') + 1).isBlank()) {
            throw new IllegalArgumentException("Datasource URL must contain a database name: " + url);
        }
        String driver = datasource.driverClassName();
        if (driver == null || driver.isBlank()) {
            throw new IllegalArgumentException("Datasource driver-class-name must be specified");
        }
        DatabaseType type = switch (driver) {
            case "org.postgresql.Driver" -> DatabaseType.POSTGRESQL;
            case "com.sybase.jdbc4.jdbc.SybDriver" -> DatabaseType.SYBASE;
            default -> throw new IllegalArgumentException("Unsupported datasource driver-class-name: " + driver);
        };
        return new ServiceDatabase(url.substring(url.lastIndexOf('/') + 1), type);
    }

    public Optional<String> parseServiceName(Path chartDirectory) {
        Path chartFile = resolveChartFile(chartDirectory);
        if (chartFile == null) {
            return Optional.empty();
        }

        HelmChart config = yamlMapper.readValue(chartFile.toFile(), HelmChart.class);
        if (config == null) {
            return Optional.empty();
        }

        String name = config.name();
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }

        if (!"application".equals(config.type())) {
            return Optional.empty();
        }

        return Optional.of(name.trim());
    }

    public boolean usesKafkaTopics(Path chartDirectory) {
        return uses(chartDirectory, "enableKafkaConfig");
    }

    public boolean usesSybase(Path chartDirectory) {
        return uses(chartDirectory, "enableSybaseConfig");
    }

    public List<EnvironmentValues.ParsedConfigMap> parseEnvironmentConfigMaps(Path chartDirectory) {
        return parseEnvironmentConfigMaps(chartDirectory, name -> true);
    }

    private boolean uses(Path chartDirectory, String key) {
        Path valuesFile = chartDirectory.resolve("values.yaml");
        if (!Files.exists(valuesFile)) {
            return false;
        }

        Values config = yamlMapper.readValue(valuesFile.toFile(), Values.class);
        if (config == null) {
            return false;
        }

        List<String> enabledConfigurations = config.enableDefaultConfiguration();
        return enabledConfigurations != null && enabledConfigurations.contains(key);
    }

    private List<EnvironmentValues.ParsedConfigMap> parseReferencedEnvironmentConfigMaps(Path chartDirectory) {
        Path valuesFile = chartDirectory.resolve("values.yaml");
        if (Files.notExists(valuesFile)) {
            return List.of();
        }

        Values values = yamlMapper.readValue(valuesFile.toFile(), Values.class);
        if (values == null) {
            throw new IllegalArgumentException("Values file is empty: " + valuesFile);
        }
        List<Values.@Nullable Volume> volumes = values.volumes();
        if (volumes == null) {
            return List.of();
        }

        Set<String> names = new HashSet<>();
        for (Values.Volume volume : volumes) {
            Values.ConfigMap volumeConfigMap = volume == null ? null : volume.configMap();
            String name = volumeConfigMap == null ? null : volumeConfigMap.name();
            if (name != null && !name.isBlank()) {
                names.add(name);
            }
        }
        if (names.isEmpty()) {
            return List.of();
        }
        return parseEnvironmentConfigMaps(chartDirectory, names::contains);
    }

    private List<ServiceTopic> parseTopics(Path chartDirectory) {
        return kafkaTopicScannerService.scan(chartDirectory);
    }

    private Optional<ServiceDatabase> parseSybaseDatabase(Path chartDirectory) {
        if (usesSybase(chartDirectory)) {
            return Optional.of(new ServiceDatabase(properties.sybaseDatabaseName(), DatabaseType.SYBASE));
        }
        return Optional.empty();
    }

    private List<EnvironmentValues.ParsedConfigMap> parseEnvironmentConfigMaps(
            Path chartDirectory, Predicate<String> includeName) {
        Path valuesFile = resolveEnvironmentValuesFile(chartDirectory);
        if (valuesFile == null) {
            return List.of();
        }

        EnvironmentValues values = yamlMapper.readValue(valuesFile.toFile(), EnvironmentValues.class);
        if (values == null) {
            throw new IllegalArgumentException("Environment values file is empty: " + valuesFile);
        }
        List<EnvironmentValues.@Nullable ConfigMap> environmentConfigMaps = values.configMaps();
        if (environmentConfigMaps == null) {
            return List.of();
        }

        List<EnvironmentValues.ParsedConfigMap> configMaps = new ArrayList<>();
        for (EnvironmentValues.ConfigMap configMap : environmentConfigMaps) {
            if (configMap == null) {
                throw new IllegalArgumentException("ConfigMap must have a name and data in " + valuesFile);
            }
            String name = configMap.name();
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("ConfigMap must have a name and data in " + valuesFile);
            }
            if (!includeName.test(name)) {
                continue;
            }
            Map<String, @Nullable String> dataEntries = configMap.data();
            if (dataEntries == null) {
                throw new IllegalArgumentException("ConfigMap must have a name and data in " + valuesFile);
            }

            addData(configMaps, name, dataEntries);
        }
        return configMaps;
    }

    private void addData(List<EnvironmentValues.ParsedConfigMap> configMaps, String name,
            Map<String, @Nullable String> dataEntries) {
        Map<String, EnvironmentValues.ApplicationConfig> data = new LinkedHashMap<>();
        for (Map.Entry<String, @Nullable String> entry : dataEntries.entrySet()) {
            String content = entry.getValue();
            if (content == null) {
                throw new IllegalArgumentException("ConfigMap data is null for " + entry.getKey());
            }
            JsonNode root = yamlMapper.readTree(content);
            if (root == null || !root.isObject()) {
                throw new IllegalArgumentException("ConfigMap data is empty for " + entry.getKey());
            }
            data.put(entry.getKey(), new EnvironmentValues.ApplicationConfig(
                    convertNode(root, properties.companyConfigKey(), EnvironmentValues.CompanyConfig.class),
                    convertNode(root, "spring", EnvironmentValues.Spring.class)));
        }
        configMaps.add(new EnvironmentValues.ParsedConfigMap(name, data));
    }

    private <T> @Nullable T convertNode(JsonNode root, String fieldName, Class<T> type) {
        JsonNode node = root.get(fieldName);
        if (node == null || node.isNull()) {
            return null;
        }
        return yamlMapper.treeToValue(node, type);
    }

    private @Nullable Path resolveEnvironmentValuesFile(Path chartDirectory) {
        Path productionFile = chartDirectory.resolve("values-prd.yaml");
        if (!Files.notExists(productionFile)) {
            return productionFile;
        }

        Path acceptanceFile = chartDirectory.resolve("values-acc.yaml");
        if (!Files.notExists(acceptanceFile)) {
            return acceptanceFile;
        }

        return null;
    }

    private @Nullable Path resolveChartFile(Path chartDirectory) {
        Path yamlPath = chartDirectory.resolve("chart.yaml");
        if (Files.exists(yamlPath)) {
            return yamlPath;
        }

        Path ymlPath = chartDirectory.resolve("chart.yml");
        if (Files.exists(ymlPath)) {
            return ymlPath;
        }

        return null;
    }
}
