package com.tomato.live;

import io.lettuce.core.RedisURI;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseUrlConfigurationTest {
    @Test
    void removesEmbeddedCredentialsAndPreservesConnectionQueryOptionsForAllPostgresSchemes() {
        String query = "sslmode=require&channel_binding=require";
        assertEquals(
                "jdbc:postgresql://db.example.test/app?" + query,
                DatabaseUrlConfiguration.toJdbcUrl(
                        "postgresql://user:p@ss:word@db.example.test/app?" + query,
                        "DATABASE_URL"));
        assertEquals(
                "jdbc:postgresql://db.example.test/app?" + query,
                DatabaseUrlConfiguration.toJdbcUrl(
                        "postgres://user:p@ss:word@db.example.test/app?" + query,
                        "DATABASE_URL"));
        assertEquals(
                "jdbc:postgresql://db.example.test/app?" + query,
                DatabaseUrlConfiguration.toJdbcUrl(
                        "jdbc:postgresql://user:p@ss:word@db.example.test/app?" + query,
                        "DATABASE_URL"));
    }

    @Test
    void preservesJdbcUrlsAndRejectsUnsupportedSchemesWithoutEchoingInput() {
        String jdbcUrl = "jdbc:postgresql://db.example.test/app?sslmode=verify-full";
        assertEquals(jdbcUrl, DatabaseUrlConfiguration.toJdbcUrl(jdbcUrl, "DATABASE_URL"));
        assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseUrlConfiguration.toJdbcUrl("jdbc:h2:mem:test", "DATABASE_URL", true));

        String unsupportedUrl = "redis://user:private-value@db.example.test";
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> DatabaseUrlConfiguration.toJdbcUrl(unsupportedUrl, "DATABASE_URL"));
        assertFalse(exception.getMessage().contains(unsupportedUrl));
    }

    @Test
    void applicationDatasourceUsesPooledUrlAndSeparateCredentials() {
        DataSourceProperties properties = new DataSourceProperties();
        properties.setUrl(
                "postgresql://url-user:p@ss:word@pooled.example.test/app?sslmode=require&channel_binding=require");
        properties.setUsername("database-user");
        properties.setPassword("database-password");

        try (var dataSource = new DatabaseUrlConfiguration().dataSource(properties, new MockEnvironment())) {
            assertEquals(
                    "jdbc:postgresql://pooled.example.test/app?sslmode=require&channel_binding=require",
                    dataSource.getJdbcUrl());
            assertEquals("database-user", dataSource.getUsername());
            assertEquals("database-password", dataSource.getPassword());
        }
    }

    @Test
    void flywayUsesUnpooledUrlCredentialsAndTimeoutProperties() {
        FluentConfiguration configuration = Flyway.configure()
                .jdbcProperties(Map.of("connectTimeout", "10", "socketTimeout", "30"));

        DatabaseUrlConfiguration.flywayCustomizer(
                        "jdbc:postgresql://url-user:p@ss:word@direct.example.test/app"
                                + "?sslmode=require&channel_binding=require",
                        "database-user",
                        "database-password")
                .customize(configuration);

        assertEquals(
                "jdbc:postgresql://direct.example.test/app?sslmode=require&channel_binding=require",
                configuration.getUrl());
        assertEquals("database-user", configuration.getUser());
        assertEquals("database-password", configuration.getPassword());
        assertEquals(Map.of("connectTimeout", "10", "socketTimeout", "30"), configuration.getJdbcProperties());
    }

    @Test
    void lettuceAcceptsRedisTlsUrls() {
        assertTrue(RedisURI.create("rediss://default:test-token@redis.example.test:6379").isSsl());
    }
}
