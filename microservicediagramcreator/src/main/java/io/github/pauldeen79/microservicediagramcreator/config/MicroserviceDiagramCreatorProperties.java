package io.github.pauldeen79.microservicediagramcreator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Application configuration, settable through application configuration files
 * or command line arguments, e.g.
 * {@code --microservicediagramcreator.company-config-key=com.othercompany}.
 */
@ConfigurationProperties(prefix = "microservicediagramcreator")
public record MicroserviceDiagramCreatorProperties(
        @DefaultValue("com.mycompany") String companyConfigKey,
        @DefaultValue("sybase") String sybaseDatabaseName) {
}
