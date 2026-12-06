package com.ticket.system;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TestDatabaseIsolationGuardTest {

    private static final String TEST_URL =
            "jdbc:mysql://localhost:3306/ticket_system_manual_review_test";

    @Test
    void acceptsOnlyTestProfileAndNonRootTestCredentials() {
        var settings = TestDatabaseIsolationGuard.validateConfiguration(validEnvironment());

        assertEquals(TEST_URL, settings.url());
        assertEquals("ticket_test_user", settings.username());
    }

    @Test
    void rejectsMissingTestProfile() {
        MockEnvironment environment = validEnvironment();
        environment.setActiveProfiles("default");

        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIsolationGuard.validateConfiguration(environment));
    }

    @Test
    void rejectsNonTestDatabaseUrlBeforeOpeningConnection() {
        MockEnvironment environment = validEnvironment();
        environment.setProperty("spring.datasource.url", "jdbc:mysql://localhost:3306/ticket_system");

        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIsolationGuard.validateConfiguration(environment));
    }

    @Test
    void rejectsRootAccount() {
        MockEnvironment environment = validEnvironment();
        environment.setProperty("TICKET_TEST_DB_USERNAME", "root");
        environment.setProperty("spring.datasource.username", "root");

        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIsolationGuard.validateConfiguration(environment));
    }

    @Test
    void rejectsMissingCredentials() {
        MockEnvironment environment = validEnvironment();
        environment.setProperty("TICKET_TEST_DB_PASSWORD", " ");
        environment.setProperty("spring.datasource.password", " ");

        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIsolationGuard.validateConfiguration(environment));
    }

    @Test
    void rejectsSchemaMutationSettings() {
        MockEnvironment environment = validEnvironment();
        environment.setProperty("spring.jpa.hibernate.ddl-auto", "update");

        assertThrows(IllegalStateException.class,
                () -> TestDatabaseIsolationGuard.validateConfiguration(environment));
    }

    private MockEnvironment validEnvironment() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("test");
        environment.setProperty("spring.datasource.url", TEST_URL);
        environment.setProperty("spring.datasource.username", "ticket_test_user");
        environment.setProperty("spring.datasource.password", "synthetic-test-password");
        environment.setProperty("TICKET_TEST_DB_USERNAME", "ticket_test_user");
        environment.setProperty("TICKET_TEST_DB_PASSWORD", "synthetic-test-password");
        environment.setProperty("spring.jpa.hibernate.ddl-auto", "validate");
        environment.setProperty("spring.sql.init.mode", "never");
        return environment;
    }
}
