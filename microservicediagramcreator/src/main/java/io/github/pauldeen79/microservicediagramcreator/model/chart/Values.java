package io.github.pauldeen79.microservicediagramcreator.model.chart;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

import org.jspecify.annotations.Nullable;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Values(
    @Nullable List<String> enableDefaultConfiguration,
    @Nullable Service service,
    @Nullable List<@Nullable Volume> volumes
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Service(@Nullable Integer port) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Volume(@Nullable ConfigMap configMap) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConfigMap(@Nullable String name) {
    }
}
