package com.cognora.platform.agent.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RuntimeRequestSignerTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void canonicalSignatureMatchesOtherRuntimes() {
        String payload = RuntimeRequestSigner.canonicalPayload(new RuntimeRequestSigner.SignatureFields(
                "post", "/chat", "b=2&a=1", "{\"message\":\"hi\"}",
                "1700000000000", "nonce-123", "platform-agent", "tenant-1", "user-1", "admin",
                RuntimeRequestSigner.sha256("user-jwt"), "device-1", "idem-1"));

        assertEquals("39aabe757f716509b1406f13cf6a361825e8392e4bea0494ad26b1fe7c88d708",
                RuntimeRequestSigner.hmac(payload, SECRET));
        assertEquals("a=1&b=2", RuntimeRequestSigner.canonicalQuery("b=2&a=1"));
    }

    @Test
    void emptyBodyAndOptionalFieldsMatchPythonFixedVector() {
        String payload = RuntimeRequestSigner.canonicalPayload(new RuntimeRequestSigner.SignatureFields(
                "GET", "/chat", "b=2&&a=1&", "",
                "1700000000000", "nonce-123", "platform-agent", "tenant-1", "user-1", "admin",
                "", "", ""));

        assertEquals("GET\n/chat\na=1&b=2\n"
                + "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855\n"
                + "1700000000000\nnonce-123\nplatform-agent\ntenant-1\nuser-1\nadmin\n\n\n\n", payload);
        assertEquals("a1bc05fc3df040b1e1a864c7b4472485a9c95711a822d25689aa42a47bf13c4e",
                RuntimeRequestSigner.hmac(payload, SECRET));
    }

    @Test
    void canonicalPayloadRejectsNewlinesInEverySignedField() {
        String[] fields = {
                "GET", "/chat", "a=1", "", "1700000000000", "nonce", "app",
                "tenant", "user", "admin", "", "device", "idem"
        };
        for (int i = 0; i < fields.length; i++) {
            if (i == 3) {
                continue; // Body bytes are hashed, so newlines cannot inject payload fields.
            }
            String[] tampered = fields.clone();
            tampered[i] += (i % 2 == 0 ? "\n" : "\r");
            String[] values = tampered;
            assertThrows(IllegalArgumentException.class, () -> RuntimeRequestSigner.canonicalPayload(
                    new RuntimeRequestSigner.SignatureFields(values[0], values[1], values[2], values[3],
                            values[4], values[5], values[6], values[7], values[8], values[9],
                            values[10], values[11], values[12])));
        }
    }
}
