package com.cognora.platform.common.log.aspect;

import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.log.dto.AuditLogRecord;
import com.cognora.platform.common.log.service.ISysAuditLogService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SysAuditLogAspectTest {

    private final ISysAuditLogService auditLogService = mock(ISysAuditLogService.class);
    private final ProceedingJoinPoint point = mock(ProceedingJoinPoint.class);
    private final MethodSignature signature = mock(MethodSignature.class);
    private final SysAuditLogAspect aspect = new SysAuditLogAspect(auditLogService, new ObjectMapper());

    @BeforeEach
    void setUp() {
        when(point.getSignature()).thenReturn(signature);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/orders");
        request.addHeader("User-Agent", "junit-agent");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void recordsSuccessfulOperationWithRequestContext() throws Throwable {
        annotatedMethod(Samples.class, "full");
        when(point.proceed()).thenReturn("ok");

        Object result = aspect.around(point, annotationOf(Samples.class, "full"));

        assertEquals("ok", result);
        AuditLogRecord record = capturedRecord();
        assertEquals("ORDER", record.getOperationType());
        assertEquals("创建订单", record.getOperationDesc());
        assertEquals(2, record.getRiskLevel());
        assertEquals(1, record.getStatus());
        assertEquals("/api/v1/orders", record.getRequestUri());
        assertEquals("POST", record.getRequestMethod());
        assertEquals("junit-agent", record.getUserAgent());
        assertNotNull(record.getCreateTime());
        assertTrue(record.getExecuteTime() >= 0);
    }

    @Test
    void recordsFailedOperationAndRethrows() throws Throwable {
        annotatedMethod(Samples.class, "full");
        when(point.proceed()).thenThrow(new IllegalStateException("boom"));

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> aspect.around(point, annotationOf(Samples.class, "full")));

        assertEquals("boom", thrown.getMessage());
        AuditLogRecord record = capturedRecord();
        assertEquals(0, record.getStatus());
        assertEquals("boom", record.getErrorMsg());
    }

    @Test
    void auditDeliveryFailureDoesNotBreakTheBusinessCall() throws Throwable {
        annotatedMethod(Samples.class, "full");
        doThrow(new IllegalStateException("audit service down")).when(auditLogService).record(any());
        when(point.proceed()).thenReturn("ok");

        Object result = aspect.around(point, annotationOf(Samples.class, "full"));

        assertEquals("ok", result);
    }

    @Test
    void skipsParamsAndResultWhenTheAnnotationOptsOut() throws Throwable {
        annotatedMethod(Samples.class, "lean");
        when(point.proceed()).thenReturn("ok");

        aspect.around(point, annotationOf(Samples.class, "lean"));

        AuditLogRecord record = capturedRecord();
        assertNull(record.getRequestParams());
        assertNull(record.getResponseData());
    }

    @Test
    void recordsParamsAndResultWhenTheAnnotationOptsIn() throws Throwable {
        annotatedMethod(Samples.class, "verbose");
        when(point.proceed()).thenReturn("ok");

        aspect.around(point, annotationOf(Samples.class, "verbose"));

        AuditLogRecord record = capturedRecord();
        assertNotNull(record.getRequestParams());
        assertEquals("\"ok\"", record.getResponseData());
    }

    private void annotatedMethod(Class<?> owner, String name) throws NoSuchMethodException {
        when(signature.getMethod()).thenReturn(owner.getDeclaredMethod(name));
    }

    private AuditLog annotationOf(Class<?> owner, String name) throws NoSuchMethodException {
        return owner.getDeclaredMethod(name).getAnnotation(AuditLog.class);
    }

    private AuditLogRecord capturedRecord() {
        ArgumentCaptor<AuditLogRecord> captor = ArgumentCaptor.forClass(AuditLogRecord.class);
        verify(auditLogService).record(captor.capture());
        return captor.getValue();
    }

    static class Samples {

        @AuditLog(operation = "创建订单", businessType = "ORDER", riskLevel = 2)
        public void full() {
        }

        @AuditLog(operation = "创建订单", businessType = "ORDER", riskLevel = 2,
                recordParams = false, recordResult = false)
        public void lean() {
        }

        @AuditLog(operation = "创建订单", businessType = "ORDER", riskLevel = 2, recordResult = true)
        public void verbose() {
        }
    }
}
