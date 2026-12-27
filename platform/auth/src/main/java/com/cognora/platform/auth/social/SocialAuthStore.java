package com.cognora.platform.auth.social;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.UUID;

@Component
class SocialAuthStore {
    static final Duration STATE_TTL = Duration.ofMinutes(5);
    static final Duration TICKET_TTL = Duration.ofSeconds(60);
    private static final String PREFIX = "auth:oauth2:";

    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    SocialAuthStore(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    void saveState(String browser, String value, State state) {
        redis.opsForValue().set(PREFIX + "state:" + browser + ":" + value, json.writeValueAsString(state), STATE_TTL);
    }

    State consumeState(String browser, String value) {
        String data = redis.opsForValue().getAndDelete(PREFIX + "state:" + browser + ":" + value);
        return data == null ? null : json.readValue(data, State.class);
    }

    void saveTicket(String browser, String value, Ticket ticket) {
        redis.opsForValue().set(PREFIX + "ticket:" + browser + ":" + value, json.writeValueAsString(ticket), TICKET_TTL);
    }

    Ticket consumeTicket(String browser, String value) {
        String data = redis.opsForValue().getAndDelete(PREFIX + "ticket:" + browser + ":" + value);
        return data == null ? null : json.readValue(data, Ticket.class);
    }

    record State(SocialProvider provider, String nonce, String verifier, String locale, UUID tenantId) {}
    record Ticket(SocialProvider provider, String subject, UUID userId, UUID tenantId) {}
}
