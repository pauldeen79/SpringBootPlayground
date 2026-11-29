package io.github.pauldeen79.microservicediagramcreator.model.chart;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EnvironmentValues(
        @Nullable String namespace,
        @Nullable String dns,
        @Nullable Integer replicaCount,
        @Nullable List<@Nullable Secret> secrets,
        @Nullable List<@Nullable ConfigMap> configMaps) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Secret(
            @Nullable String name,
            @Nullable Map<String, @Nullable String> data) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ConfigMap(
            @Nullable String name,
            @Nullable Map<String, @Nullable String> data) {
    }

    public record ParsedConfigMap(
            String name,
            Map<String, ApplicationConfig> data) {
    }

    /**
     * Parsed embedded ConfigMap data. The company part is extracted from the
     * top-level key configured via
     * {@code microservicediagramcreator.company-config-key}, so this record is
     * assembled manually instead of being bound directly by Jackson.
     */
    public record ApplicationConfig(
            @Nullable CompanyConfig company,
            @Nullable Spring spring) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CompanyConfig(
            @JsonProperty("security.oauth2") @Nullable SecurityOauth2 securityOauth2,
            @JsonProperty("web.rest-clients") @Nullable Map<String, RestClient> webRestClients) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SecurityOauth2(
            @JsonProperty("resourceservers") @Nullable Map<String, ResourceServer> resourceServers) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResourceServer(
            @JsonProperty("jwt.issuer-uri") @Nullable String jwtIssuerUri) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RestClient(
            @JsonProperty("base-url") @Nullable String baseUrl,
            @JsonProperty("auth.oauth-context") @Nullable String authOauthContext) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Spring(
            @Nullable Datasource datasource,
            @JsonProperty("security.oauth2") @Nullable SpringSecurityOauth2 securityOauth2) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Datasource(
            @Nullable String url,
            @JsonProperty("driver-class-name") @Nullable String driverClassName,
            @Nullable Hikari hikari) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Hikari(
            @JsonProperty("pool-name") @Nullable String poolName,
            @JsonProperty("minimum-idle") @Nullable Integer minimumIdle,
            @JsonProperty("maximum-pool-size") @Nullable Integer maximumPoolSize) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SpringSecurityOauth2(
            @Nullable Client client) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Client(
            @JsonProperty("provider.productie.issuer-uri") @Nullable String providerProductieIssuerUri,
            @JsonProperty("registration.productie.authorization-grant-type") @Nullable String registrationProductieAuthorizationGrantType) {
    }
}
