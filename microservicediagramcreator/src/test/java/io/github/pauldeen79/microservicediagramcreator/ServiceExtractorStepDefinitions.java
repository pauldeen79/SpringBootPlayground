package io.github.pauldeen79.microservicediagramcreator;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.github.pauldeen79.microservicediagramcreator.model.Service;
import io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceTopic;
import io.github.pauldeen79.microservicediagramcreator.service.KafkaTopicScannerService;
import io.github.pauldeen79.microservicediagramcreator.service.ServiceExtractorService;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ServiceExtractorStepDefinitions {

    @Autowired
    private ServiceExtractorService serviceExtractorService;

    @Autowired
    private KafkaTopicScannerService kafkaTopicScannerService;

    private Path root;
    private List<Service> services;
    private List<ServiceTopic> topics;

    @Before
    public void setUp() throws IOException {
        root = Files.createTempDirectory("service-extractor-");
    }

    @After
    public void tearDown() throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    @Given("the service scan contains file {string} with content:")
    public void theServiceScanContainsFile(String relativePath, String content) throws IOException {
        Path file = root.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @When("services are extracted from the scan directory")
    public void servicesAreExtracted() {
        services = serviceExtractorService.findAll(root.toString());
    }

    @Then("the extracted service names and aliases should be:")
    public void extractedServiceNamesAndAliases(List<List<String>> expected) {
        assertEquals(expected, services.stream().map(service -> List.of(service.name(), service.alias())).toList());
    }

    @Then("the REST client keys for extracted service {string} should be:")
    public void restClientKeysForExtractedService(String name, List<String> expected) {
        Service service = services.stream().filter(candidate -> candidate.name().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError("Service not found: " + name));
        assertEquals(expected, service.restClients().stream().map(restClient -> restClient.name()).toList()); // NOSONAR
    }

    @Then("the databases for extracted service {string} should be:")
    public void databasesForExtractedService(String name, List<List<String>> expected) {
        Service service = services.stream().filter(candidate -> candidate.name().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError("Service not found: " + name));
        assertEquals(expected, service.databases().stream()
                .map(database -> List.of(database.name(), database.type().name())).toList());
    }

    @When("Kafka topics are scanned")
    public void kafkaTopicsAreScanned() {
        topics = kafkaTopicScannerService.scan(root.resolve("helm"));
    }

    @Then("no Kafka topics should be found")
    public void noKafkaTopicsShouldBeFound() {
        assertTrue(topics.isEmpty());
    }

    @Then("the scanned Kafka topics should be:")
    public void scannedKafkaTopics(List<List<String>> expected) {
        assertEquals(expected, topicRows(topics));
    }

    @Then("the Kafka topics for extracted service {string} should be:")
    public void kafkaTopicsForExtractedService(String name, List<List<String>> expected) {
        Service service = services.stream().filter(candidate -> candidate.name().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError("Service not found: " + name));
        assertEquals(expected, topicRows(service.topics()));
    }

    @Then("scanning Kafka topics should fail with the source path {string}")
    public void scanningKafkaTopicsShouldFailWithSourcePath(String relativePath) {
        Path chartDirectory = root.resolve("helm");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> kafkaTopicScannerService.scan(chartDirectory));
        assertTrue(error.getMessage().contains(root.resolve(relativePath).toString()), error.getMessage());
    }

    @Then("scanning Kafka topics from a missing repository should fail")
    public void scanningKafkaTopicsFromMissingRepositoryShouldFail() {
        Path chartDirectory = root.resolve("missing").resolve("helm");
        assertThrows(UncheckedIOException.class,
                () -> kafkaTopicScannerService.scan(chartDirectory));
    }

    private static List<List<String>> topicRows(List<ServiceTopic> serviceTopics) {
        return serviceTopics.stream()
                .map(topic -> List.of(topic.name(), Boolean.toString(topic.receive()), Boolean.toString(topic.send())))
                .toList();
    }

    @Then("extracting services should fail with an error containing {string}")
    public void extractingServicesShouldFailWithErrorContaining(String expectedMessage) {
        String scanDirectory = root.toString();
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> serviceExtractorService.findAll(scanDirectory));
        assertTrue(error.getMessage().contains(expectedMessage), error.getMessage());
    }

    @Then("extracting services from a missing scan directory should fail")
    public void extractingServicesFromMissingDirectoryShouldFail() {
        String missingDirectory = root.resolve("missing").toString();
        assertThrows(UncheckedIOException.class, () -> serviceExtractorService.findAll(missingDirectory));
    }

    @Then("extracting services with invalid referenced ConfigMap data should fail")
    public void extractingServicesWithInvalidReferencedConfigMapShouldFail() {
        String scanDirectory = root.toString();
        assertThrows(JacksonException.class, () -> serviceExtractorService.findAll(scanDirectory));
    }
}
