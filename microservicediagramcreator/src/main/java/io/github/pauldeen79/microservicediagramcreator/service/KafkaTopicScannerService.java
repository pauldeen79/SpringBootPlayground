package io.github.pauldeen79.microservicediagramcreator.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;

import io.github.pauldeen79.microservicediagramcreator.model.Service.ServiceTopic;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class KafkaTopicScannerService {

    public List<ServiceTopic> scan(Path chartDirectory) {
        Path repository = chartDirectory.toAbsolutePath().normalize().getParent();
        if (repository == null) {
            throw new IllegalArgumentException("Chart directory has no parent: " + chartDirectory);
        }

        JavaParser parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.BLEEDING_EDGE));
        Map<String, ServiceTopic> topics = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(repository)) {
            for (Path path : paths.filter(Files::isRegularFile).filter(KafkaTopicScannerService::isCandidate)
                    .sorted().toList()) {
                ParseResult<CompilationUnit> result = parser.parse(path);
                if (!result.isSuccessful() || result.getResult().isEmpty()) {
                    throw new IllegalArgumentException("Could not parse Java source " + path + ": "
                            + result.getProblems());
                }
                CompilationUnit unit = result.getResult().orElseThrow();
                String fileName = path.getFileName().toString();
                if (isProducer(fileName)) {
                    scanProducer(unit, path, topics);
                } else {
                    scanListener(unit, path, topics);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not scan Java sources under " + repository, e);
        }
        return List.copyOf(topics.values());
    }

    private static boolean isCandidate(Path path) {
        String fileName = path.getFileName().toString();
        return isProducer(fileName) || fileName.endsWith("EventListener.java");
    }

    private static boolean isProducer(String fileName) {
        return fileName.endsWith("EventProducer.java") || fileName.endsWith("EventProducter.java");
    }

    private static void scanProducer(CompilationUnit unit, Path path, Map<String, ServiceTopic> topics) {
        for (ClassOrInterfaceType type : unit.findAll(ClassOrInterfaceType.class)) {
            if (type.getNameAsString().equals("KafkaTemplate")) {
                scanKafkaTemplate(type, path, topics);
            }
        }
    }

    private static void scanKafkaTemplate(ClassOrInterfaceType type, Path path, Map<String, ServiceTopic> topics) {
        var arguments = type.getTypeArguments();
        if (arguments.isEmpty() || arguments.get().size() != 2) {
            log.warn("Cannot extract event type from KafkaTemplate in {}: {}", path, type);
            return;
        }
        Type eventType = arguments.get().get(1);
        if (!eventType.isClassOrInterfaceType()
                || eventType.asClassOrInterfaceType().getTypeArguments().isPresent()) {
            log.warn("Cannot extract event type from KafkaTemplate in {}: {}", path, type);
            return;
        }
        addTopic(topics, eventType.asClassOrInterfaceType().getNameAsString(), false, true);
    }

    private static void scanListener(CompilationUnit unit, Path path, Map<String, ServiceTopic> topics) {
        for (AnnotationExpr annotation : unit.findAll(AnnotationExpr.class)) {
            if (annotation.getName().getIdentifier().equals("KafkaListener")) {
                scanKafkaListener(annotation, path, topics);
            }
        }
    }

    private static void scanKafkaListener(AnnotationExpr annotation, Path path, Map<String, ServiceTopic> topics) {
        if (!annotation.isNormalAnnotationExpr()) {
            log.warn("Cannot extract topics from KafkaListener in {}: {}", path, annotation);
            return;
        }
        var topicPairs = annotation.asNormalAnnotationExpr().getPairs().stream()
                .filter(pair -> pair.getNameAsString().equals("topics")).toList();
        if (topicPairs.isEmpty()) {
            log.warn("Cannot extract topics from KafkaListener in {}: {}", path, annotation);
            return;
        }
        topicPairs.forEach(pair -> scanTopicExpression(pair.getValue(), path, topics));
    }

    private static void scanTopicExpression(Expression expression, Path path, Map<String, ServiceTopic> topics) {
        if (expression.isArrayInitializerExpr()) {
            expression.asArrayInitializerExpr().getValues()
                    .forEach(value -> scanTopicExpression(value, path, topics));
        } else if (expression.isFieldAccessExpr()
                && (expression.asFieldAccessExpr().getScope().isNameExpr()
                    || expression.asFieldAccessExpr().getScope().isFieldAccessExpr())) {
            Expression scope = expression.asFieldAccessExpr().getScope();
            String name = scope.isNameExpr() ? scope.asNameExpr().getNameAsString()
                    : scope.asFieldAccessExpr().getNameAsString();
            addTopic(topics, name, true, false);
        } else {
            log.warn("Cannot extract event type from KafkaListener topic in {}: {}", path, expression);
        }
    }

    private static void addTopic(Map<String, ServiceTopic> topics, String name, boolean receive, boolean send) {
        topics.merge(name, new ServiceTopic(name, receive, send),
                (existing, added) -> new ServiceTopic(name,
                        existing.receive() || added.receive(), existing.send() || added.send()));
    }
}
