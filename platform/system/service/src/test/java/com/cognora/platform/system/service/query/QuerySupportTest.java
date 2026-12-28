package com.cognora.platform.system.service.query;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * QuerySupport 单元测试。
 */
class QuerySupportTest {

    @Test
    void toUuidAcceptsUuidAndStringAndRejectsInvalid() {
        UUID uuid = UUID.randomUUID();

        assertEquals(uuid, QuerySupport.toUuid(uuid));
        assertEquals(uuid, QuerySupport.toUuid(uuid.toString()));
        assertNull(QuerySupport.toUuid(null));
        assertNull(QuerySupport.toUuid("not-a-uuid"));
        assertNull(QuerySupport.toUuid(123));
    }

    @Test
    void normalizeIdsFiltersNullsAndDuplicatesPreservingOrder() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        assertEquals(List.of(first, second),
                QuerySupport.normalizeIds(Arrays.asList(first, null, first, second)));
        assertTrue(QuerySupport.normalizeIds(null).isEmpty());
        assertTrue(QuerySupport.normalizeIds(Collections.singletonList(null)).isEmpty());
    }

    @Test
    void toIntHandlesNumbersAndInvalidValues() {
        assertEquals(5, QuerySupport.toInt(5));
        assertEquals(100, QuerySupport.toInt(100L));
        assertEquals(7, QuerySupport.toInt(7.9));
        assertEquals(0, QuerySupport.toInt(null));
        assertEquals(0, QuerySupport.toInt("invalid"));
    }
}
