package com.faircourt.common.testsupport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Test helper for "secrets from files" (Security baseline, design 5.7): starts an empty Spring Boot application with
 * the calling service's real {@code application.yaml} and reads one property back, so the test sees what a service
 * would see without needing a database or a container.
 */
public final class SecretFiles {

    private SecretFiles() {}

    /** Context with no beans: only the configuration files are processed. */
    @Configuration(proxyBeanMethods = false)
    static class EmptyConfiguration {}

    /**
     * Returns {@code spring.datasource.password} as the service resolves it, with {@code environmentValue} standing in
     * for the environment variable {@code SPRING_DATASOURCE_PASSWORD} (given as a default property, which is the
     * lowest precedence, so it cannot hide a configuration-tree value) and {@code secretsDirectory} imported as a
     * configuration tree in addition to the folder the service's own {@code spring.config.import} names. Only the
     * main {@code application.yaml} is read (not the test-only {@code config/application.yaml}), so the environment
     * value is the one the production file asks for.
     */
    public static String datasourcePassword(Path secretsDirectory, String environmentValue) {
        SpringApplication application = new SpringApplicationBuilder(EmptyConfiguration.class)
                .web(WebApplicationType.NONE)
                .logStartupInfo(false)
                .properties("SPRING_DATASOURCE_PASSWORD=" + environmentValue)
                .build();
        try (ConfigurableApplicationContext context = application.run(
                "--spring.config.location=classpath:/application.yaml",
                "--spring.config.import=optional:configtree:" + secretsDirectory.toAbsolutePath() + "/")) {
            return context.getEnvironment().getProperty("spring.datasource.password");
        }
    }

    /** The {@code spring.config.import} value written in the calling service's {@code application.yaml}. */
    public static Object configImportOfApplicationYaml() {
        try {
            List<PropertySource<?>> sources =
                    new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"));
            return sources.getFirst().getProperty("spring.config.import");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
