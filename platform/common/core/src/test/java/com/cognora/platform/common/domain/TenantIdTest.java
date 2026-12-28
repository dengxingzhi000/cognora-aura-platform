package com.cognora.platform.common.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TenantId 值对象单元测试。
 */
class TenantIdTest {

    @Test
    void factoriesAndConversions() {
        UUID raw = UUID.randomUUID();
        TenantId tenantId = TenantId.from(raw);

        assertEquals(raw, tenantId.toUUID());
        assertEquals(raw.toString(), tenantId.toString());
        assertEquals(tenantId, TenantId.fromString(raw.toString()));
        assertEquals(tenantId.hashCode(), TenantId.fromString(raw.toString()).hashCode());
        assertNotNull(TenantId.generate().toUUID());
    }

    @Test
    void rejectsNullAndBlankInput() {
        assertThrows(NullPointerException.class, () -> TenantId.from(null));
        assertThrows(IllegalArgumentException.class, () -> TenantId.fromString(null));
        assertThrows(IllegalArgumentException.class, () -> TenantId.fromString("   "));
        assertThrows(IllegalArgumentException.class, () -> TenantId.fromString("not-a-uuid"));
    }

    @Test
    void comparisonAndEquality() {
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        TenantId a = TenantId.from(first);

        assertEquals(1, a.compareTo(null));
        assertTrue(a.compareTo(TenantId.from(second)) < 0);
        assertEquals(a, TenantId.from(first));
        assertNotEquals(a, TenantId.from(second));
        assertFalse(a.equals("not-a-tenant-id"));
    }
}
