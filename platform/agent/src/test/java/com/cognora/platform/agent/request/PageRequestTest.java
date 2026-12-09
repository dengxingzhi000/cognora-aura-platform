package com.cognora.platform.agent.request;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PageRequestTest {

    @Test
    void acceptsBoundaryValues() {
        assertDoesNotThrow(() -> new PageRequest(1, 0));
        assertDoesNotThrow(() -> new PageRequest(100, 0));
        assertDoesNotThrow(() -> new PageRequest(20, 500));
    }

    @Test
    void rejectsLimitOutsideRange() {
        assertInvalid(() -> new PageRequest(0, 0));
        assertInvalid(() -> new PageRequest(101, 0));
    }

    @Test
    void rejectsNegativeOffset() {
        assertInvalid(() -> new PageRequest(20, -1));
    }

    private void assertInvalid(Runnable construction) {
        ResponseStatusException error = assertThrows(ResponseStatusException.class, construction::run);
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Invalid pagination", error.getReason());
    }
}
