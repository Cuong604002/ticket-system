package com.ticket.system.service;

import com.ticket.system.TestDatabaseIsolationGuard;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.InetAddress;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestDatabaseIsolationGuard.class)
class TicketClassificationLifecycleIntegrationTest {

    private static final String EXPECTED_DATABASE = "ticket_system_manual_review_test";
    private static final String EXPECTED_JDBC_URL =
            "jdbc:mysql://localhost:3306/" + EXPECTED_DATABASE;
    private static final String AI_CLASSIFICATIONS_PATH = "/internal/v1/classifications";

    private static MockWebServer mockAiServer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Environment environment;

    @Autowired
    private ObjectMapper objectMapper;

    private final List<Long> createdTicketIds = new ArrayList<>();

    @BeforeAll
    static void startMockAiServer() throws IOException {
        ensureMockServerStarted();
    }

    @AfterAll
    static void stopMockAiServer() throws IOException {
        if (mockAiServer != null) {
            mockAiServer.shutdown();
            mockAiServer = null;
        }
    }

    @DynamicPropertySource
    static void overrideAiServiceBaseUrl(DynamicPropertyRegistry registry) throws IOException {
        ensureMockServerStarted();
        registry.add("ai.service.base-url", () -> mockAiServer.url("/").toString());
    }

    private static synchronized void ensureMockServerStarted() throws IOException {
        if (mockAiServer == null) {
            mockAiServer = new MockWebServer();
            mockAiServer.start(InetAddress.getByName("127.0.0.1"), 0);
        }
    }

    @AfterEach
    void cleanupCreatedFixtures() {
        List<Long> idsToDelete = new ArrayList<>(createdTicketIds);
        createdTicketIds.clear();

        for (Long ticketId : idsToDelete) {
            jdbcTemplate.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", ticketId);
            jdbcTemplate.update("DELETE FROM ticket_history WHERE ticket_id = ?", ticketId);
            jdbcTemplate.update("DELETE FROM tickets WHERE id = ?", ticketId);

            Integer remainingTickets = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM tickets WHERE id = ?",
                    Integer.class,
                    ticketId
            );
            assertEquals(0, remainingTickets,
                    "Synthetic fixture must not remain in test database after cleanup");
        }
    }

    @Test
    void happyPathNewToCompletedPersistsTicketAndStatusHistory() throws Exception {
        assertDatabaseTargetAndEnginesBeforeWriting();

        AtomicInteger aiRequests = new AtomicInteger();
        mockAiServer.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (!"POST".equals(request.getMethod())
                        || !AI_CLASSIFICATIONS_PATH.equals(request.getPath())) {
                    return new MockResponse().setResponseCode(404);
                }
                aiRequests.incrementAndGet();
                JsonNode payload = objectMapper.readTree(request.getBody().readUtf8());
                String requestId = payload.path("requestId").asText();
                String body = "{\"requestId\":\"" + requestId + "\","
                        + "\"category\":\"PAYMENT\","
                        + "\"confidenceScore\":0.94,"
                        + "\"modelVersion\":\"synthetic-gemini-flash\","
                        + "\"abstained\":false,"
                        + "\"reason\":\"Synthetic integration test payment classification.\"}";
                return new MockResponse()
                        .setResponseCode(200)
                        .setHeader("Content-Type", "application/json")
                        .setBody(body);
            }
        });

        Long ticketId = createSyntheticTicket(
                "Synthetic IT Customer",
                "Synthetic payment refund request for integration test."
        );

        mockMvc.perform(post("/api/tickets/{id}/classify", ticketId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ticketId))
                .andExpect(jsonPath("$.status").value("CLASSIFIED"))
                .andExpect(jsonPath("$.category").value("PAYMENT"));

        assertEquals(1, aiRequests.get());
        Map<String, Object> classifiedRow = loadTicketRow(ticketId);
        assertEquals("CLASSIFIED", classifiedRow.get("status"));
        assertEquals("PAYMENT", classifiedRow.get("category"));
        assertNull(classifiedRow.get("match_score"));

        mockMvc.perform(post("/api/tickets/{id}/route", ticketId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ticketId))
                .andExpect(jsonPath("$.status").value("ROUTED"))
                .andExpect(jsonPath("$.assignedDepartment").value("PAYMENT_DEPARTMENT"))
                .andExpect(jsonPath("$.routedAt").isNotEmpty());

        Map<String, Object> routedRow = loadTicketRow(ticketId);
        assertEquals("ROUTED", routedRow.get("status"));
        assertEquals("PAYMENT", routedRow.get("category"));
        assertEquals("PAYMENT_DEPARTMENT", routedRow.get("assigned_department"));
        assertNotNull(routedRow.get("routed_at"));

        mockMvc.perform(patch("/api/tickets/{id}/status", ticketId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "IN_PROGRESS",
                                  "changedBy": "  Operator One  ",
                                  "note": "  Started handling payment ticket  "
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ticketId))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        assertEquals("IN_PROGRESS", loadTicketRow(ticketId).get("status"));
        List<Map<String, Object>> afterInProgress = loadStatusHistoryRows(ticketId);
        assertEquals(1, afterInProgress.size());
        assertStatusHistoryRow(
                afterInProgress.get(0),
                "ROUTED",
                "IN_PROGRESS",
                "Operator One",
                "Started handling payment ticket"
        );

        mockMvc.perform(patch("/api/tickets/{id}/status", ticketId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "COMPLETED",
                                  "changedBy": "Operator Two",
                                  "note": "Completed payment investigation"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ticketId))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        assertEquals("COMPLETED", loadTicketRow(ticketId).get("status"));
        List<Map<String, Object>> afterCompleted = loadStatusHistoryRows(ticketId);
        assertEquals(2, afterCompleted.size());
        assertStatusHistoryRow(
                afterCompleted.get(0),
                "ROUTED",
                "IN_PROGRESS",
                "Operator One",
                "Started handling payment ticket"
        );
        assertStatusHistoryRow(
                afterCompleted.get(1),
                "IN_PROGRESS",
                "COMPLETED",
                "Operator Two",
                "Completed payment investigation"
        );
    }

    @Test
    void aiServiceFailureReturns503ProblemDetailAndKeepsTicketNew() throws Exception {
        assertDatabaseTargetAndEnginesBeforeWriting();

        AtomicInteger aiRequests = new AtomicInteger();
        mockAiServer.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (!"POST".equals(request.getMethod())
                        || !AI_CLASSIFICATIONS_PATH.equals(request.getPath())) {
                    return new MockResponse().setResponseCode(404);
                }
                aiRequests.incrementAndGet();
                return new MockResponse()
                        .setResponseCode(503)
                        .setHeader("Content-Type", "application/json")
                        .setBody("{\"detail\":\"synthetic ai service unavailable\"}");
            }
        });

        Long ticketId = createSyntheticTicket(
                "Synthetic IT Failure Customer",
                "Synthetic content when AI service returns 503."
        );

        mockMvc.perform(post("/api/tickets/{id}/classify", ticketId))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.title").value("Service Unavailable"))
                .andExpect(jsonPath("$.detail").value("AI classification service is unavailable."));

        assertEquals(1, aiRequests.get());
        Map<String, Object> ticketRow = loadTicketRow(ticketId);
        assertEquals("NEW", ticketRow.get("status"));
        assertNull(ticketRow.get("category"));
        assertNull(ticketRow.get("assigned_department"));
        assertNull(ticketRow.get("routed_at"));
        assertEquals(0, loadStatusHistoryRows(ticketId).size());
    }

    private Long createSyntheticTicket(String customerName, String content) throws Exception {
        String payload = objectMapper.writeValueAsString(Map.of(
                "customerName", customerName,
                "content", content
        ));
        MvcResult result = mockMvc.perform(post("/api/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andReturn();

        JsonNode responseJson = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(responseJson.path("category").isMissingNode()
                || responseJson.path("category").isNull());
        Long ticketId = responseJson.get("id").asLong();
        assertTrue(ticketId > 0);
        createdTicketIds.add(ticketId);
        return ticketId;
    }

    private Map<String, Object> loadTicketRow(Long ticketId) {
        return jdbcTemplate.queryForMap(
                "SELECT status, category, match_score, assigned_department, routed_at "
                        + "FROM tickets WHERE id = ?",
                ticketId
        );
    }

    private List<Map<String, Object>> loadStatusHistoryRows(Long ticketId) {
        return jdbcTemplate.queryForList(
                "SELECT old_status, new_status, changed_by, note, changed_at "
                        + "FROM ticket_status_history WHERE ticket_id = ? ORDER BY id ASC",
                ticketId
        );
    }

    private void assertStatusHistoryRow(
            Map<String, Object> row,
            String expectedOldStatus,
            String expectedNewStatus,
            String expectedChangedBy,
            String expectedNote) {
        assertEquals(expectedOldStatus, row.get("old_status"));
        assertEquals(expectedNewStatus, row.get("new_status"));
        assertEquals(expectedChangedBy, row.get("changed_by"));
        assertEquals(expectedNote, row.get("note"));
        assertNotNull(row.get("changed_at"));
    }

    private void assertDatabaseTargetAndEnginesBeforeWriting() throws Exception {
        assertTrue(environment.acceptsProfiles(Profiles.of("test")),
                "The test profile must be active");
        assertEquals(EXPECTED_JDBC_URL, environment.getProperty("spring.datasource.url"),
                "The configured JDBC URL must target only the test database");

        try (Connection connection = dataSource.getConnection()) {
            assertEquals(EXPECTED_JDBC_URL, connection.getMetaData().getURL(),
                    "The actual JDBC connection URL must target only the test database");
            try (Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery("SELECT DATABASE()")) {
                assertTrue(resultSet.next());
                assertEquals(EXPECTED_DATABASE, resultSet.getString(1),
                        "The connected MySQL catalog must be the dedicated test database");
            }
        }

        Map<String, String> engines = jdbcTemplate.query(
                "SELECT TABLE_NAME, ENGINE FROM information_schema.TABLES "
                        + "WHERE TABLE_SCHEMA = DATABASE() "
                        + "AND TABLE_NAME IN ('tickets', 'ticket_history', 'ticket_status_history')",
                resultSet -> {
                    Map<String, String> tableEngines = new HashMap<>();
                    while (resultSet.next()) {
                        tableEngines.put(
                                resultSet.getString("TABLE_NAME"),
                                resultSet.getString("ENGINE")
                        );
                    }
                    return tableEngines;
                }
        );

        assertEquals("InnoDB", engines.get("tickets"));
        assertEquals("InnoDB", engines.get("ticket_history"));
        assertEquals("InnoDB", engines.get("ticket_status_history"));
    }
}
