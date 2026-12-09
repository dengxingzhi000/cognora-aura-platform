package com.cognora.platform.agent.request;

import java.util.UUID;
import java.util.regex.Pattern;

import com.cognora.platform.agent.api.AgentPatterns;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Normalized {@code Idempotency-Key} header value.
 *
 * <p>A missing header gets a fresh UUID so the runtime always receives a key; a provided value is
 * trimmed and validated against the header charset instead of being forwarded blindly.
 */
public record IdempotencyKey(String value) {

    private static final int MAX_LENGTH = 128;
    private static final Pattern ALLOWED = Pattern.compile(AgentPatterns.IDEMPOTENCY_KEY);

    public IdempotencyKey {
        if (value == null || value.isBlank() || value.length() > MAX_LENGTH
                || !ALLOWED.matcher(value).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Idempotency-Key");
        }
    }

    public static IdempotencyKey of(String header) {
        if (header == null || header.isBlank()) {
            return new IdempotencyKey(UUID.randomUUID().toString());
        }
        return new IdempotencyKey(header.trim());
    }
}
