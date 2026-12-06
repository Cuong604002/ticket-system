package com.ticket.system;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TestDatabaseIsolationGuardContextTest {

    private static final String EXPECTED_URL =
            "jdbc:mysql://localhost:3306/ticket_system_manual_review_test";
    private static final String EXPECTED_DATABASE = "ticket_system_manual_review_test";
    private static final String EXPECTED_USER = "ticket_test_user";
    private static final String EXPECTED_SQL =
            "SELECT DATABASE(), SUBSTRING_INDEX(CURRENT_USER(), '@', 1)";

    @Test
    void rejectsMissingCredentialsBeforeCreatingDataSourceOrDependentBean() {
        Harness harness = new Harness(EXPECTED_DATABASE, EXPECTED_USER);
        Map<String, Object> properties = validProperties();
        properties.put("TICKET_TEST_DB_PASSWORD", "");
        properties.put("spring.datasource.password", "");

        assertContextRejected(properties, harness);

        assertFalse(harness.events.contains("datasource-created"));
        assertFalse(harness.events.contains("dependent-bean-created"));
    }

    @Test
    void rejectsWrongUrlBeforeCreatingDataSourceOrDependentBean() {
        Harness harness = new Harness(EXPECTED_DATABASE, EXPECTED_USER);
        Map<String, Object> properties = validProperties();
        properties.put("spring.datasource.url", "jdbc:mysql://localhost:3306/ticket_system");

        assertContextRejected(properties, harness);

        assertFalse(harness.events.contains("datasource-created"));
        assertFalse(harness.events.contains("dependent-bean-created"));
    }

    @Test
    void rejectsUnexpectedConnectedDatabaseBeforeCreatingDependentBean() {
        Harness harness = new Harness("ticket_system", EXPECTED_USER);

        assertContextRejected(validProperties(), harness);

        assertTrue(harness.events.contains("datasource-created"));
        assertTrue(harness.events.contains("guard-connection-opened"));
        assertTrue(harness.events.contains("guard-database-checked"));
        assertFalse(harness.events.contains("dependent-bean-created"));
    }

    @Test
    void rejectsUnexpectedCurrentUserBeforeCreatingDependentBean() {
        Harness harness = new Harness(EXPECTED_DATABASE, "root");

        assertContextRejected(validProperties(), harness);

        assertTrue(harness.events.contains("guard-database-checked"));
        assertTrue(harness.events.contains("guard-user-checked"));
        assertFalse(harness.events.contains("dependent-bean-created"));
    }

    @Test
    void verifiesDatasourceBeforeDependentBeanIsCreated() {
        Harness harness = new Harness(EXPECTED_DATABASE, EXPECTED_USER);

        try (AnnotationConfigApplicationContext context =
                     createContext(validProperties(), harness)) {
            context.refresh();

            assertTrue(context.isActive());
            assertEquals(EXPECTED_SQL, harness.executedSql);
            assertEventOrder(harness.events,
                    "datasource-created",
                    "guard-connection-opened",
                    "guard-jdbc-url-checked",
                    "guard-query-executed",
                    "guard-database-checked",
                    "guard-user-checked",
                    "guard-connection-closed",
                    "dependent-bean-created");
        }
    }

    private void assertContextRejected(Map<String, Object> properties, Harness harness) {
        try (AnnotationConfigApplicationContext context = createContext(properties, harness)) {
            assertThrows(RuntimeException.class, context::refresh);
            assertFalse(context.isActive());
        }
    }

    private AnnotationConfigApplicationContext createContext(
            Map<String, Object> properties,
            Harness harness) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().setActiveProfiles("test");
        context.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("isolated-guard-context-test", properties)
        );
        context.registerBean("guardHarness", Harness.class, () -> harness);
        context.registerBean("testDataSource", DataSource.class,
                () -> createMockDataSource(harness));
        context.register(TestDatabaseIsolationGuard.class, DependentBeanConfiguration.class);
        return context;
    }

    private DataSource createMockDataSource(Harness harness) {
        harness.events.add("datasource-created");

        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        DatabaseMetaData metadata = mock(DatabaseMetaData.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);

        try {
            when(dataSource.getConnection()).thenAnswer(invocation -> {
                harness.events.add("guard-connection-opened");
                return connection;
            });
            when(connection.getMetaData()).thenReturn(metadata);
            when(metadata.getURL()).thenAnswer(invocation -> {
                harness.events.add("guard-jdbc-url-checked");
                return EXPECTED_URL;
            });
            when(connection.createStatement()).thenReturn(statement);
            when(statement.executeQuery(anyString())).thenAnswer(invocation -> {
                harness.executedSql = invocation.getArgument(0);
                if (!EXPECTED_SQL.equals(harness.executedSql)) {
                    throw new AssertionError("Guard issued an unexpected verification query.");
                }
                harness.events.add("guard-query-executed");
                return resultSet;
            });
            when(resultSet.next()).thenReturn(true);
            when(resultSet.getString(1)).thenAnswer(invocation -> {
                harness.events.add("guard-database-checked");
                return harness.actualDatabase;
            });
            when(resultSet.getString(2)).thenAnswer(invocation -> {
                harness.events.add("guard-user-checked");
                return harness.actualUser;
            });
            doAnswer(invocation -> {
                harness.events.add("guard-connection-closed");
                return null;
            }).when(connection).close();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to construct mock JDBC objects.");
        }

        return dataSource;
    }

    private Map<String, Object> validProperties() {
        Map<String, Object> properties = new HashMap<>();
        properties.put("spring.datasource.url", EXPECTED_URL);
        properties.put("spring.datasource.username", EXPECTED_USER);
        properties.put("spring.datasource.password", "synthetic-password");
        properties.put("TICKET_TEST_DB_USERNAME", EXPECTED_USER);
        properties.put("TICKET_TEST_DB_PASSWORD", "synthetic-password");
        properties.put("spring.jpa.hibernate.ddl-auto", "validate");
        properties.put("spring.sql.init.mode", "never");

        // Mask machine-level datasource overrides so this context test is deterministic.
        properties.put("spring.datasource.hikari.jdbc-url", "");
        properties.put("spring.datasource.hikari.username", "");
        properties.put("spring.datasource.hikari.password", "");
        properties.put("spring.datasource.hikari.data-source-class-name", "");
        properties.put("spring.datasource.jndi-name", "");
        properties.put("spring.datasource.type", "");
        return properties;
    }

    private void assertEventOrder(List<String> events, String... expectedOrder) {
        int previousIndex = -1;
        for (String event : expectedOrder) {
            int currentIndex = events.indexOf(event);
            assertTrue(currentIndex > previousIndex,
                    () -> "Expected event " + event + " after prior events; actual=" + events);
            previousIndex = currentIndex;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class DependentBeanConfiguration {
        @Bean(name = "entityManagerFactoryMarker")
        Object entityManagerFactoryMarker(DataSource dataSource, Harness harness) {
            assertTrue(dataSource instanceof DataSource);
            harness.events.add("dependent-bean-created");
            return new Object();
        }
    }

    static class Harness {
        private final List<String> events = new ArrayList<>();
        private final String actualDatabase;
        private final String actualUser;
        private String executedSql;

        Harness(String actualDatabase, String actualUser) {
            this.actualDatabase = actualDatabase;
            this.actualUser = actualUser;
        }
    }
}
