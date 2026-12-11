package com.cognora.platform.approval.service.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cognora.platform.approval.domain.entity.SysPermissionApproval;
import com.cognora.platform.approval.mapper.SysPermissionApprovalMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 权限审批申请日志的输入净化测试。
 *
 * <p>{@code applicantId} 来自 HTTP 请求体，属于外部输入，必须经过
 * {@code LogUtils.sanitizeForLog} 后才能进入日志行。</p>
 */
class SysPermissionApprovalServiceImplLoggingTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(SysPermissionApprovalServiceImpl.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private final SysPermissionApprovalMapper mapper = mock(SysPermissionApprovalMapper.class);
    private final SysPermissionApprovalServiceImpl service = new SysPermissionApprovalServiceImpl();

    private Level originalLevel;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.insert(any(SysPermissionApproval.class))).thenReturn(1);

        originalLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        logger.setLevel(originalLevel);
    }

    @Test
    void submitApprovalDoesNotLetLineBreaksForgeALogLine() {
        SysPermissionApproval approval = new SysPermissionApproval()
                .setApplicantId("u-1\r\n[INFO] forged log line")
                .setApprovalType(2);

        service.submitApproval(approval);

        assertTrue(hasMessageContaining("u-1__[INFO] forged log line"),
                "applicantId 必须以净化后的形式出现在日志里");
        assertNoControlCharacters();
    }

    @Test
    void submitApprovalDoesNotLetControlCharactersReachTheLog() {
        SysPermissionApproval approval = new SysPermissionApproval()
                .setApplicantId("u-1" + (char) 0x1B + "[31m")
                .setApprovalType(2);

        service.submitApproval(approval);

        assertNoControlCharacters();
    }

    @Test
    void submitApprovalRendersNullApplicantIdInsteadOfFailing() {
        SysPermissionApproval approval = new SysPermissionApproval()
                .setApprovalType(2);

        service.submitApproval(approval);

        assertTrue(hasMessageContaining("null"), "空值应渲染为 null 而不是抛异常");
        assertNoControlCharacters();
    }

    private boolean hasMessageContaining(String fragment) {
        return appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains(fragment));
    }

    private void assertNoControlCharacters() {
        for (ILoggingEvent event : appender.list) {
            String message = event.getFormattedMessage();
            assertFalse(message.matches(".*[\\x00-\\x1F\\x7F].*"),
                    "日志里出现了控制字符: " + message);
        }
    }
}
