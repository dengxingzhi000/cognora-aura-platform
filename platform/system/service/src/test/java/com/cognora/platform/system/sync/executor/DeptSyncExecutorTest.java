package com.cognora.platform.system.sync.executor;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.baomidou.dynamic.datasource.annotation.DS;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * DeptSyncExecutor 单元测试。
 */
class DeptSyncExecutorTest {

    private DeptSyncExecutor executor;
    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        executor = new DeptSyncExecutor();
        logger = (Logger) LoggerFactory.getLogger(DeptSyncExecutor.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void syncToAuditDbSanitizesNewlinesInDeptName() {
        UUID deptId = UUID.randomUUID();

        executor.syncToAuditDb(deptId, "研发\r\n部");

        assertEquals(1, appender.list.size());
        String message = appender.list.get(0).getFormattedMessage();
        assertTrue(message.contains("研发__部"));
        assertFalse(message.contains("\r"));
        assertFalse(message.contains("\n"));
    }

    @Test
    void syncToApprovalDbSanitizesNewlinesInDeptName() {
        UUID deptId = UUID.randomUUID();

        executor.syncToApprovalDb(deptId, "研发\n部");

        assertEquals(1, appender.list.size());
        assertTrue(appender.list.get(0).getFormattedMessage().contains("研发_部"));
    }

    @Test
    void nullDeptIdIsSkippedWithWarning() {
        executor.syncToAuditDb(null, "任意部门");
        executor.syncToApprovalDb(null, "任意部门");

        assertEquals(2, appender.list.size());
        assertTrue(appender.list.stream().allMatch(e -> e.getLevel() == Level.WARN));
    }

    @Test
    void nullDeptNameIsAllowed() {
        executor.syncToAuditDb(UUID.randomUUID(), null);

        assertEquals(1, appender.list.size());
        assertEquals(Level.DEBUG, appender.list.get(0).getLevel());
        assertTrue(appender.list.get(0).getFormattedMessage().contains("name: null"));
    }

    @Test
    void sanitizesControlCharactersAndTruncatesLongDeptNameViaCommonUtility() {
        String controlName = "研发" + (char) 0x00 + "部" + (char) 0x7F;
        executor.syncToAuditDb(UUID.randomUUID(), controlName);
        assertTrue(appender.list.get(0).getFormattedMessage().contains("研发_部_"));

        appender.list.clear();
        executor.syncToApprovalDb(UUID.randomUUID(), "x".repeat(300));
        String message = appender.list.get(0).getFormattedMessage();
        assertTrue(message.contains("..."));
        assertFalse(message.contains("x".repeat(260)));
    }

    @Test
    void datasourceAndTransactionalAnnotationsArePreserved() throws Exception {
        Method audit = DeptSyncExecutor.class.getMethod("syncToAuditDb", UUID.class, String.class);
        Method approval = DeptSyncExecutor.class.getMethod("syncToApprovalDb", UUID.class, String.class);

        assertEquals("audit", audit.getAnnotation(DS.class).value());
        assertEquals("approval", approval.getAnnotation(DS.class).value());
        assertArrayEquals(new Class<?>[]{Exception.class}, audit.getAnnotation(Transactional.class).rollbackFor());
        assertArrayEquals(new Class<?>[]{Exception.class}, approval.getAnnotation(Transactional.class).rollbackFor());
    }
}
