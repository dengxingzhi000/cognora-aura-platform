package com.cognora.platform.common.tenant;

import com.cognora.platform.common.tenant.quota.QuotaService;
import com.cognora.platform.common.tenant.quota.QuotaType;
import com.cognora.platform.common.tenant.quota.RequireQuotaCheck;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * QuotaChecker 单元测试。
 */
class QuotaCheckerTest {

    private QuotaService quotaService;
    private QuotaChecker quotaChecker;

    static class Fixture {
        @RequireQuotaCheck(quotaType = QuotaType.ORDERS, increment = 2)
        public void annotated() {
        }

        public void unannotated() {
        }
    }

    @BeforeEach
    void setUp() {
        quotaService = mock(QuotaService.class);
        quotaChecker = new QuotaChecker(quotaService);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    private JoinPoint joinPointFor(String methodName) throws Exception {
        Method method = Fixture.class.getMethod(methodName);
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getMethod()).thenReturn(method);
        JoinPoint joinPoint = mock(JoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        return joinPoint;
    }

    @Test
    void skipsWhenTenantContextMissing() throws Exception {
        quotaChecker.checkQuota(joinPointFor("annotated"));

        verifyNoInteractions(quotaService);
    }

    @Test
    void skipsWhenAnnotationMissing() throws Exception {
        TenantContextHolder.setTenantId(UUID.randomUUID());

        quotaChecker.checkQuota(joinPointFor("unannotated"));

        verifyNoInteractions(quotaService);
    }

    @Test
    void passesWhenQuotaAvailable() throws Exception {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        when(quotaService.checkAndConsumeQuota(tenantId, QuotaType.ORDERS, 2)).thenReturn(true);

        assertDoesNotThrow(() -> quotaChecker.checkQuota(joinPointFor("annotated")));
        verify(quotaService).checkAndConsumeQuota(tenantId, QuotaType.ORDERS, 2);
    }

    @Test
    void throwsQuotaExceededWhenQuotaInsufficient() throws Exception {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        when(quotaService.checkAndConsumeQuota(tenantId, QuotaType.ORDERS, 2)).thenReturn(false);

        QuotaChecker.QuotaExceededException ex = assertThrows(
                QuotaChecker.QuotaExceededException.class,
                () -> quotaChecker.checkQuota(joinPointFor("annotated")));
        assertTrue(ex.getMessage().contains(QuotaType.ORDERS.getDescription()));
    }

    @Test
    void quotaTypeExposesMetadata() {
        assertEquals("User Count", QuotaType.USERS.getDescription());
        assertEquals("current_users", QuotaType.USERS.getCurrentField());
        assertEquals("max_users", QuotaType.USERS.getMaxField());
        assertEquals(6, QuotaType.values().length);
    }
}
