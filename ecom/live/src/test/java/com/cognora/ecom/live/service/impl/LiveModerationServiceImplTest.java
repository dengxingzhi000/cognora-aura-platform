package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.realtime.LiveMetrics;
import com.cognora.platform.common.exception.BusinessException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LiveModerationServiceImplTest {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private LiveModerationServiceImpl serviceWithWords(List<String> words) {
        LiveProperties properties = new LiveProperties();
        properties.getModeration().setBlockedWords(words);
        properties.getModeration().setMaxMessageLength(500);
        return new LiveModerationServiceImpl(properties, new LiveMetrics(meterRegistry));
    }

    @Test
    void stripsControlCharsAndTrims() {
        LiveModerationServiceImpl service = serviceWithWords(List.of());
        assertEquals("hello world", service.sanitize("  he\u0007llo\n world  "));
        assertEquals("", service.sanitize(null));
    }

    @Test
    void blockedWordIsCaseInsensitive() {
        LiveModerationServiceImpl service = serviceWithWords(List.of("坏词", "spam"));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.validate("this is SPAM"));
        assertEquals(400, ex.getCode());
        assertEquals("MESSAGE_BLOCKED", ex.getMessage());
        assertEquals(1.0, meterRegistry.counter("live.moderation.blocked").count());
    }

    @Test
    void exactlyMaxLengthIsAllowedAndOverIsRejected() {
        LiveModerationServiceImpl service = serviceWithWords(List.of("坏词"));
        assertDoesNotThrow(() -> service.validate("a".repeat(500)));
        assertThrows(IllegalArgumentException.class, () -> service.validate("a".repeat(501)));
    }

    @Test
    void emptyContentIsRejected() {
        LiveModerationServiceImpl service = serviceWithWords(List.of());
        assertThrows(IllegalArgumentException.class, () -> service.validate("   "));
        assertThrows(IllegalArgumentException.class, () -> service.validate(null));
    }

    @Test
    void emptyConfigBlocksNothing() {
        LiveModerationServiceImpl service = serviceWithWords(List.of());
        assertDoesNotThrow(() -> service.validate("任何内容"));
    }
}
