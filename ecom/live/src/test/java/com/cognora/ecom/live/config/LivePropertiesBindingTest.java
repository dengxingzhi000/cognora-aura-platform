package com.cognora.ecom.live.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 纯 Binder 绑定测试（不启动 Spring 上下文），钉住 env 占位 / 逗号分隔敏感词等部署期绑定行为。
 */
class LivePropertiesBindingTest {

    private LiveProperties bind(Map<String, String> properties) {
        Binder binder = new Binder(new MapConfigurationPropertySource(properties));
        return binder.bind("cognora.live", Bindable.of(LiveProperties.class))
                .orElseGet(LiveProperties::new);
    }

    @Test
    void bindsDefaults() {
        LiveProperties properties = bind(Map.of());

        assertEquals(500, properties.getModeration().getMaxMessageLength());
        assertNotNull(properties.getModeration().getBlockedWords());
        assertTrue(properties.getModeration().getBlockedWords().isEmpty());
        assertEquals(2000, properties.getChat().getMinIntervalMs());
        assertEquals(20, properties.getChat().getMaxPerMinute());
        assertEquals(30, properties.getLike().getMaxPerMinute());
        assertEquals(200, properties.getLike().getBatchFlushIntervalMs());
        assertEquals(30000, properties.getPresence().getFlushIntervalMs());
        assertEquals(86400, properties.getPresence().getPeakTtlSeconds());
        assertEquals(60, properties.getTicket().getTtlSeconds());
    }

    @Test
    void bindsCommaSeparatedBlockedWordsAndOverrides() {
        LiveProperties properties = bind(Map.of(
                "cognora.live.moderation.blocked-words", "bad, spam,  ",
                "cognora.live.chat.max-per-minute", "5",
                "cognora.live.ticket.ttl-seconds", "30"));

        List<String> words = properties.getModeration().getBlockedWords();
        List<String> nonBlank = words.stream().filter(w -> w != null && !w.isBlank()).toList();
        assertEquals(List.of("bad", "spam"), nonBlank);
        assertEquals(5, properties.getChat().getMaxPerMinute());
        assertEquals(30, properties.getTicket().getTtlSeconds());
    }

    @Test
    void bindsEmptyBlockedWordsPlaceholderWithoutFailing() {
        LiveProperties properties = bind(Map.of("cognora.live.moderation.blocked-words", ""));

        assertNotNull(properties.getModeration().getBlockedWords());
        assertTrue(properties.getModeration().getBlockedWords().stream()
                .allMatch(w -> w == null || w.isBlank()));
    }
}
