package com.cognora.platform.auth.social;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialAuthStoreTest {
    @Test
    @SuppressWarnings("unchecked")
    void onlyTheSameBrowserCanUseTheTicketAndRedisConsumesItAtomically() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        Map<String, String> entries = new HashMap<>();
        doAnswer(invocation -> {
            entries.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), eq(Duration.ofSeconds(60)));
        when(values.getAndDelete(anyString())).thenAnswer(invocation -> entries.remove(invocation.getArgument(0)));

        SocialAuthStore store = new SocialAuthStore(redis, JsonMapper.builder().build());
        var ticket = new SocialAuthStore.Ticket(SocialProvider.APPLE, "subject", UUID.randomUUID(), UUID.randomUUID());
        store.saveTicket("browser", "ticket", ticket);

        assertThat(store.consumeTicket("another-browser", "ticket")).isNull();
        assertThat(store.consumeTicket("browser", "ticket")).isEqualTo(ticket);
        assertThat(store.consumeTicket("browser", "ticket")).isNull();
        verify(values).set(eq("auth:oauth2:ticket:browser:ticket"), anyString(), eq(Duration.ofSeconds(60)));
    }
}
