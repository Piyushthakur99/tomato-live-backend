package com.tomato.live;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayConfigurationCustomizer;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.net.URI;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
public class DatabaseUrlConfiguration {
    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(DataSourceProperties properties, Environment environment) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(toJdbcUrl(
                properties.determineUrl(),
                "spring.datasource.url",
                environment.acceptsProfiles(Profiles.of("prod"))));
        dataSource.setUsername(properties.determineUsername());
        dataSource.setPassword(properties.determinePassword());
        if (properties.getDriverClassName() != null) {
            dataSource.setDriverClassName(properties.getDriverClassName());
        }
        return dataSource;
    }

    @Bean
    FlywayConfigurationCustomizer flywayJdbcUrlCustomizer(
            @Value("${spring.flyway.url:}") String url,
            @Value("${spring.flyway.user:}") String username,
            @Value("${spring.flyway.password:}") String password,
            Environment environment) {
        return flywayCustomizer(url, username, password, environment.acceptsProfiles(Profiles.of("prod")));
    }

    static FlywayConfigurationCustomizer flywayCustomizer(String url, String username, String password) {
        return flywayCustomizer(url, username, password, false);
    }

    private static FlywayConfigurationCustomizer flywayCustomizer(
            String url, String username, String password, boolean production) {
        return configuration -> {
            if (url == null || url.isBlank()) {
                return;
            }
            Map<String, String> configuredJdbcProperties = configuration.getJdbcProperties();
            Map<String, String> jdbcProperties = configuredJdbcProperties == null
                    ? Collections.emptyMap()
                    : new HashMap<>(configuredJdbcProperties);
            configuration.dataSource(toJdbcUrl(url, "spring.flyway.url", production), username, password);
            configuration.jdbcProperties(jdbcProperties);
        };
    }

    static String toJdbcUrl(String url, String propertyName) {
        return toJdbcUrl(url, propertyName, false);
    }

    static String toJdbcUrl(String url, String propertyName, boolean requirePostgres) {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException(propertyName + " must not be blank");
        }

        String candidate = url.trim();
        if (candidate.startsWith("jdbc:")) {
            if (requirePostgres && !candidate.startsWith("jdbc:postgresql://")) {
                throw new IllegalArgumentException(propertyName + " must use a PostgreSQL JDBC URL in prod");
            }
            return candidate;
        }
        if (candidate.startsWith("postgresql://")) {
            return toJdbcPostgresUrl(candidate, propertyName);
        }
        if (candidate.startsWith("postgres://")) {
            return toJdbcPostgresUrl(candidate, propertyName);
        }
        throw new IllegalArgumentException(
                propertyName + " must use a jdbc:, postgresql:, or postgres: URL scheme");
    }

    private static String toJdbcPostgresUrl(String url, String propertyName) {
        try {
            URI uri = URI.create(url);
            String authority = uri.getRawAuthority();
            if (authority == null || uri.getHost() == null) {
                throw new IllegalArgumentException();
            }
            int userInfoEnd = authority.lastIndexOf('@');
            if (userInfoEnd >= 0) {
                authority = authority.substring(userInfoEnd + 1);
            }
            StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://")
                    .append(authority)
                    .append(uri.getRawPath() == null ? "" : uri.getRawPath());
            if (uri.getRawQuery() != null) {
                jdbcUrl.append('?').append(uri.getRawQuery());
            }
            String result = jdbcUrl.toString();
            if (!result.startsWith("jdbc:postgresql://")) {
                throw new IllegalArgumentException();
            }
            return result;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(propertyName + " must be a valid PostgreSQL URL");
        }
    }
}
