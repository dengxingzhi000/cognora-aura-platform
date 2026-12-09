package com.cognora.platform.agent.request;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdempotencyKeyTest {

    @Test
    void generatesKeyWhenHeaderIsMissing() {
        IdempotencyKey key = IdempotencyKey.of(null);

        assertTrue(key.value().matches("[A-Za-z0-9._:-]+"));
        assertNotEquals(key, IdempotencyKey.of(" "));
    }

    @Test
    void generatesKeyWhenHeaderIsBlank() {
        assertTrue(IdempotencyKey.of("   ").value().matches("[A-Za-z0-9._:-]+"));
    }

    @Test
    void trimsProvidedHeader() {
        assertEquals("idem-123", IdempotencyKey.of("  idem-123  ").value());
    }

    @Test
    void rejectsUnsafeCharacters() {
        assertInvalid("idem 123");
        assertInvalid("idem/123");
        assertInvalid("idem#123");
    }

    @Test
    void rejectsOverlongHeader() {
        assertInvalid("a".repeat(129));
    }

    @Test
    void enforcesInvariantOnDirectConstruction() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> new IdempotencyKey("bad key"));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Invalid Idempotency-Key", error.getReason());
    }

    private void assertInvalid(String value) {
        ResponseStatusException error = assertThrows(ResponseStatusException.class, () -> IdempotencyKey.of(value));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Invalid Idempotency-Key", error.getReason());
    }
}
