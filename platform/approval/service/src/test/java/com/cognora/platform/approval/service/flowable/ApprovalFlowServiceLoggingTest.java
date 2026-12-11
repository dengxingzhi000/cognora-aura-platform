package com.cognora.platform.approval.service.flowable;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.flowable.engine.HistoryService;
import org.flowable.engine.RuntimeService;
import org.flowable.engine.TaskService;
import org.flowable.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 审批流程日志的输入净化测试。
 *
 * <p>流程参数（processKey / businessKey / applicantId）会进入日志行，
 * 必须经过 {@code LogUtils.sanitizeForLog}：换行符与控制字符都要被抹平，
 * 否则外部输入可以伪造出一整行日志。</p>
 */
class ApprovalFlowServiceLoggingTest {

    private final Logger logger = (Logger) LoggerFactory.getLogger(ApprovalFlowService.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    private final RuntimeService runtimeService = mock(RuntimeService.class);
    private final TaskService taskService = mock(TaskService.class);
    private final HistoryService historyService = mock(HistoryService.class);

    private final ApprovalFlowService service =
            new ApprovalFlowService(runtimeService, taskService, historyService);

    private Level originalLevel;

    @BeforeEach
    void captureLogs() {
        originalLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void restoreLogger() {
        logger.detachAppender(appender);
        appender.stop();
        logger.setLevel(originalLevel);
    }

    @Test
    void startProcessDoesNotLetLineBreaksForgeALogLine() {
        stubProcessInstance();
        String businessKey = "biz\r\n[INFO] forged log line";

        service.startProcess("approval-flow", businessKey, "PURCHASE", "u-1", Map.of());

        assertTrue(hasMessageContaining("biz__[INFO] forged log line"),
                "businessKey 必须以净化后的形式出现在日志里");
        assertNoRawLineBreaks();
    }

    @Test
    void startProcessDoesNotLetControlCharactersReachTheLog() {
        stubProcessInstance();
        String applicantId = "u-1" + (char) 0x1B + "[31m";

        service.startProcess("approval-flow", "biz-1", "PURCHASE", applicantId, Map.of());

        assertNoControlCharacters();
    }

    @Test
    void startProcessRendersNullKeysInsteadOfFailing() {
        stubProcessInstance();

        service.startProcess(null, null, null, null, null);

        assertTrue(hasMessageContaining("null"), "空值应渲染为 null 而不是抛异常");
        assertNoRawLineBreaks();
    }

    private void stubProcessInstance() {
        ProcessInstance processInstance = mock(ProcessInstance.class);
        when(processInstance.getId()).thenReturn("pi-1");
        when(runtimeService.startProcessInstanceByKey(nullable(String.class), nullable(String.class), anyMap()))
                .thenReturn(processInstance);
    }

    private boolean hasMessageContaining(String fragment) {
        return appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .anyMatch(message -> message.contains(fragment));
    }

    private void assertNoRawLineBreaks() {
        for (ILoggingEvent event : appender.list) {
            String message = event.getFormattedMessage();
            assertFalse(message.contains("\r"), "日志里出现了裸回车: " + message);
            assertFalse(message.contains("\n"), "日志里出现了裸换行: " + message);
        }
    }

    private void assertNoControlCharacters() {
        for (ILoggingEvent event : appender.list) {
            String message = event.getFormattedMessage();
            assertFalse(message.matches(".*[\\x00-\\x1F\\x7F].*"),
                    "日志里出现了控制字符: " + message);
        }
    }
}
