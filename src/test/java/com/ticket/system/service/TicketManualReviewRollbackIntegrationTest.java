package com.ticket.system.service;

import com.ticket.system.dto.ManualClassificationRequest;
import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = "spring.datasource.url=jdbc:mysql://localhost:3306/ticket_system_manual_review_test"
)
@ActiveProfiles("test")
@Import(com.ticket.system.TestDatabaseIsolationGuard.class)
class TicketManualReviewRollbackIntegrationTest {

    private static final String EXPECTED_DATABASE = "ticket_system_manual_review_test";
    private static final String EXPECTED_JDBC_URL =
            "jdbc:mysql://localhost:3306/" + EXPECTED_DATABASE;

    @Autowired
    private Environment environment;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private TicketService ticketService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private Long createdTicketId;

    @AfterEach
    void cleanupCreatedFixture() {
        if (createdTicketId == null) {
            return;
        }
        Long ticketId = createdTicketId;
        createdTicketId = null;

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

    @Test
    void manualReviewRollsBackTicketAndHistoryAfterFlush() throws Exception {
        assertDatabaseTargetAndEnginesBeforeWriting();

        Ticket fixture = newSyntheticPendingReviewTicket();
        Ticket savedFixture = ticketRepository.saveAndFlush(fixture);
        Long ticketId = savedFixture.getId();
        assertNotNull(ticketId);
        createdTicketId = ticketId;
        assertNotEquals(1L, ticketId, "Fixture must not use Ticket ID 1");
        String ticketCode = savedFixture.getTicketCode();
        double originalMatchScore = savedFixture.getMatchScore();

        ManualClassificationRequest request = new ManualClassificationRequest();
        request.setCategory("PAYMENT");
        request.setReviewerName("Synthetic rollback reviewer");
        request.setNote("Synthetic note for transaction rollback verification");

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);

        RollbackProbeException thrown = assertThrows(
                RollbackProbeException.class,
                () -> transactionTemplate.execute(status -> {
                    assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
                    ticketService.reviewTicket(ticketId, request);
                    entityManager.flush();
                    throw new RollbackProbeException();
                })
        );

        assertNotNull(thrown, "The deliberate rollback exception must be observed");
        assertFalse(
                TransactionSynchronizationManager.isActualTransactionActive(),
                "The TransactionTemplate transaction must have ended after rollback"
        );

        // These JDBC reads use a new connection after the transaction has ended.
        Map<String, Object> persistedTicket = jdbcTemplate.queryForMap(
                "SELECT status, category, match_score FROM tickets WHERE id = ?",
                ticketId
        );
        assertEquals("PENDING_REVIEW", persistedTicket.get("status"));
        assertEquals("UNCATEGORIZED", persistedTicket.get("category"));
        assertEquals(
                originalMatchScore,
                ((Number) persistedTicket.get("match_score")).doubleValue(),
                0.0000001
        );

        Integer historyCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ticket_history WHERE ticket_id = ?",
                Integer.class,
                ticketId
        );
        assertEquals(0, historyCount);

        System.out.printf(
                "Manual Review rollback verified for synthetic Ticket %s (ID %d).%n",
                ticketCode,
                ticketId
        );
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
                        + "AND TABLE_NAME IN ('tickets', 'ticket_history')",
                resultSet -> {
                    Map<String, String> tableEngines = new java.util.HashMap<>();
                    while (resultSet.next()) {
                        tableEngines.put(
                                resultSet.getString("TABLE_NAME"),
                                resultSet.getString("ENGINE")
                        );
                    }
                    return tableEngines;
                }
        );

        assertEquals("InnoDB", engines.get("tickets"),
                "tickets must exist and use InnoDB before the test writes");
        assertEquals("InnoDB", engines.get("ticket_history"),
                "ticket_history must exist and use InnoDB before the test writes");
    }

    private Ticket newSyntheticPendingReviewTicket() {
        Ticket ticket = new Ticket();
        String uniqueSuffix = UUID.randomUUID().toString().replace("-", "")
                .substring(0, 16).toUpperCase();
        ticket.setTicketCode("TCK-RB-" + uniqueSuffix);
        ticket.setCustomerName("Synthetic rollback test");
        ticket.setContent("Synthetic content used only to verify transaction rollback.");
        ticket.setStatus("PENDING_REVIEW");
        ticket.setCategory("UNCATEGORIZED");
        ticket.setMatchScore(0.314159);
        ticket.setCreatedAt(LocalDateTime.now());
        return ticket;
    }

    private static final class RollbackProbeException extends RuntimeException {
    }
}
