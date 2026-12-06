package com.ticket.system;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.sql.DataSource;

/**
 * Validates effective configuration before datasource creation, then checks
 * Spring's actual DataSource before JPA/Hibernate initialization. The probe
 * performs connection metadata and SELECT checks only.
 */
@TestConfiguration(proxyBeanMethods = false)
public final class TestDatabaseIsolationGuard {

    private static final String EXPECTED_DATABASE = "ticket_system_manual_review_test";
    private static final String EXPECTED_URL =
            "jdbc:mysql://localhost:3306/" + EXPECTED_DATABASE;

    @Bean
    static BeanPostProcessor verifyActualTestDataSource(Environment environment) {
        GuardSettings settings = validateConfiguration(environment);
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof DataSource dataSource) {
                    verifyConnectedDatabase(dataSource, settings);
                }
                return bean;
            }
        };
    }

    static GuardSettings validateConfiguration(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of("test"))) {
            throw new IllegalStateException("Spring test context requires the test profile.");
        }

        String url = environment.getProperty("spring.datasource.url");
        if (!EXPECTED_URL.equals(url)) {
            throw new IllegalStateException(
                    "Spring test datasource URL is not the dedicated test database."
            );
        }

        String hikariUrl = environment.getProperty("spring.datasource.hikari.jdbc-url");
        if (!isBlank(hikariUrl) && !EXPECTED_URL.equals(hikariUrl)) {
            throw new IllegalStateException(
                    "Spring test Hikari URL override is not the dedicated test database."
            );
        }
        if (!isBlank(environment.getProperty("spring.datasource.jndi-name"))) {
            throw new IllegalStateException(
                    "JNDI datasource overrides are not allowed for Spring tests."
            );
        }

        String expectedUsername = environment.getProperty("TICKET_TEST_DB_USERNAME");
        String expectedPassword = environment.getProperty("TICKET_TEST_DB_PASSWORD");
        if (isBlank(expectedUsername) || isBlank(expectedPassword)) {
            throw new IllegalStateException(
                    "TICKET_TEST_DB_USERNAME and TICKET_TEST_DB_PASSWORD are required."
            );
        }

        String username = environment.getProperty("spring.datasource.username");
        String password = environment.getProperty("spring.datasource.password");
        if (isBlank(username) || isBlank(password)
                || !expectedUsername.equals(username)
                || !expectedPassword.equals(password)) {
            throw new IllegalStateException(
                    "Spring test datasource credentials do not match the required test credentials."
            );
        }
        if ("root".equalsIgnoreCase(username)) {
            throw new IllegalStateException("MySQL root is not allowed for Spring tests.");
        }

        String hikariUsername = environment.getProperty("spring.datasource.hikari.username");
        String hikariPassword = environment.getProperty("spring.datasource.hikari.password");
        if ((!isBlank(hikariUsername) && !username.equals(hikariUsername))
                || (!isBlank(hikariPassword) && !password.equals(hikariPassword))) {
            throw new IllegalStateException(
                    "Spring test Hikari credentials do not match the required test credentials."
            );
        }
        if (!isBlank(environment.getProperty("spring.datasource.hikari.data-source-class-name"))
                || !isBlank(environment.getProperty("spring.datasource.type"))) {
            throw new IllegalStateException(
                    "Custom datasource implementations are not allowed in Spring tests."
            );
        }

        if (!"validate".equalsIgnoreCase(
                environment.getProperty("spring.jpa.hibernate.ddl-auto"))) {
            throw new IllegalStateException(
                    "Spring test Hibernate DDL mode must be validate."
            );
        }
        if (!"never".equalsIgnoreCase(environment.getProperty("spring.sql.init.mode"))) {
            throw new IllegalStateException(
                    "Spring test SQL initialization must be disabled."
            );
        }

        return new GuardSettings(url, username, password);
    }

    private static void verifyConnectedDatabase(DataSource dataSource, GuardSettings settings) {
        try (Connection connection = dataSource.getConnection()) {
            if (!EXPECTED_URL.equals(connection.getMetaData().getURL())) {
                throw new IllegalStateException(
                        "Connected JDBC URL is not the dedicated test database."
                );
            }
            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery(
                         "SELECT DATABASE(), SUBSTRING_INDEX(CURRENT_USER(), '@', 1)")) {
                if (!resultSet.next()
                        || !EXPECTED_DATABASE.equals(resultSet.getString(1))
                        || !settings.username().equalsIgnoreCase(resultSet.getString(2))) {
                    throw new IllegalStateException(
                            "Connected MySQL database or account is not the approved test target."
                    );
                }
            }
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            // Avoid propagating driver messages, which may include connection details.
            throw new IllegalStateException(
                    "Could not verify the isolated Spring test datasource; no test context was started."
            );
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    record GuardSettings(String url, String username, String password) {
    }
}
