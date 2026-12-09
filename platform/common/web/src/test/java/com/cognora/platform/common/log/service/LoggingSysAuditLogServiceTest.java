package com.cognora.platform.common.log.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cognora.platform.common.log.dto.AuditLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The fallback sink writes audit events into the application log, so its values must be
 * sanitized against log-line injection just like every other external input.
 */
class LoggingSysAuditLogServiceTest {

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(LoggingSysAuditLogService.class);
    private final LoggingSysAuditLogService service = new LoggingSysAuditLogService();

    @BeforeEach
    void setUp() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void operationTypeCannotForgeExtraLogLines() {
        service.record(AuditLogRecord.builder()
                .operationType("ORDER\n[INFO] forged log line")
                .operationDesc("创建订单")
                .build());

        String message = appender.list.get(0).getFormattedMessage();
        assertFalse(message.contains("\n"));
        assertFalse(message.contains("\r"));
        assertTrue(message.contains("ORDER_[INFO] forged log line"));
    }

    @Test
    void controlCharactersOtherThanLineBreaksAreNeutralized() {
        service.record(AuditLogRecord.builder()
                .operationType("A" + (char) 0x1F + "B")
                .build());

        String message = appender.list.get(0).getFormattedMessage();
        assertFalse(message.matches(".*[\\x00-\\x1F\\x7F].*"));
    }

    @Test
    void longValuesAreTruncatedInsteadOfFloodingTheLog() {
        service.record(AuditLogRecord.builder()
                .operationDesc("x".repeat(5000))
                .build());

        String message = appender.list.get(0).getFormattedMessage();
        assertTrue(message.length() < 1000);
    }

    @Test
    void loginFailureIsSanitizedToo() {
        service.recordLoginFailure("operator\r\n[INFO] forged", "10.0.0.1", "bad password");

        String message = appender.list.get(0).getFormattedMessage();
        assertFalse(message.contains("\n"));
        assertFalse(message.contains("\r"));
    }

    @Test
    void securityEventKeepsEveryField() {
        service.recordSecurityEvent("PERMISSION_DENIED", 3, UUID.randomUUID(), "operator",
                "10.0.0.1", "order:1", false, "details");

        ILoggingEvent event = appender.list.get(0);
        assertTrue(event.getFormattedMessage().startsWith("audit security event=PERMISSION_DENIED risk=3 "));
        assertTrue(event.getFormattedMessage().contains("operator"));
        assertTrue(event.getFormattedMessage().contains("order:1"));
    }
}
