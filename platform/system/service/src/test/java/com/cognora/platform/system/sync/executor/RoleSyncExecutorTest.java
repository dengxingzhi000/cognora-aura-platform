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
 * RoleSyncExecutor 单元测试。
 */
class RoleSyncExecutorTest {

    private RoleSyncExecutor executor;
    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void setUp() {
        executor = new RoleSyncExecutor();
        logger = (Logger) LoggerFactory.getLogger(RoleSyncExecutor.class);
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
    void syncToApprovalDbSanitizesExternalInputs() {
        UUID roleId = UUID.randomUUID();

        executor.syncToApprovalDb(roleId, "管理员\r\n伪造行", "ROLE\r\nADMIN");

        assertEquals(1, appender.list.size());
        String message = appender.list.get(0).getFormattedMessage();
        assertTrue(message.contains("管理员__伪造行"));
        assertTrue(message.contains("ROLE__ADMIN"));
        assertFalse(message.contains("\r"));
        assertFalse(message.contains("\n"));
    }

    @Test
    void nullRoleIdIsSkippedWithWarning() {
        executor.syncToApprovalDb(null, "管理员", "ROLE_ADMIN");
        executor.markRoleDeletedInApprovalDb(null);

        assertEquals(2, appender.list.size());
        assertTrue(appender.list.stream().allMatch(e -> e.getLevel() == Level.WARN));
    }

    @Test
    void datasourceAndTransactionalAnnotationsArePreserved() throws Exception {
        Method sync = RoleSyncExecutor.class.getMethod("syncToApprovalDb", UUID.class, String.class, String.class);
        Method markDeleted = RoleSyncExecutor.class.getMethod("markRoleDeletedInApprovalDb", UUID.class);

        assertEquals("approval", sync.getAnnotation(DS.class).value());
        assertEquals("approval", markDeleted.getAnnotation(DS.class).value());
        assertArrayEquals(new Class<?>[]{Exception.class}, sync.getAnnotation(Transactional.class).rollbackFor());
        assertArrayEquals(new Class<?>[]{Exception.class}, markDeleted.getAnnotation(Transactional.class).rollbackFor());
    }
}
