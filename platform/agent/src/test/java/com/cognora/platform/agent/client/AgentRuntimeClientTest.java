package com.cognora.platform.agent.client;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.cognora.platform.agent.config.AgentProperties;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.exception.RuntimeCallException;
import com.cognora.platform.common.rest.signature.InternalSignatureSecretResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentRuntimeClientTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void refusesToStartWithoutStrongSharedSecret() {
        InternalSignatureSecretResolver resolver = mock(InternalSignatureSecretResolver.class);
        when(resolver.resolveSecret()).thenReturn("short");

        assertThrows(IllegalStateException.class, () -> new AgentRuntimeClient(properties(URI.create("http://127.0.0.1:1")), resolver, new ObjectMapper(), new SimpleMeterRegistry()));
    }

    @Test
    void sendsSignedTrustedIdentityAndPlatformTokenWithoutForwardingAuthorization() throws Exception {
        AtomicReference<Map<String, String>> headers = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat", exchange -> {
            headers.set(Map.of(
                    "app", exchange.getRequestHeaders().getFirst("X-App-Id"),
                    "tenant", exchange.getRequestHeaders().getFirst("X-Tenant-Id"),
                    "user", exchange.getRequestHeaders().getFirst("X-User-Id"),
                    "role", exchange.getRequestHeaders().getFirst("X-User-Role"),
                    "platformToken", String.valueOf(exchange.getRequestHeaders().getFirst("X-Platform-Token")),
                    "device", String.valueOf(exchange.getRequestHeaders().getFirst("X-Device-ID")),
                    "idempotency", String.valueOf(exchange.getRequestHeaders().getFirst("Idempotency-Key")),
                    "authorization", String.valueOf(exchange.getRequestHeaders().getFirst("Authorization")),
                    "signature", exchange.getRequestHeaders().getFirst("X-Signature")));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"status\":\"done\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            InternalSignatureSecretResolver resolver = mock(InternalSignatureSecretResolver.class);
            when(resolver.resolveSecret()).thenReturn(SECRET);
            AgentRuntimeClient client = new AgentRuntimeClient(
                    properties(URI.create("http://127.0.0.1:" + server.getAddress().getPort())), resolver, new ObjectMapper(), new SimpleMeterRegistry());
            AgentIdentity identity = new AgentIdentity("tenant-1", "user-1", "manager", "user-jwt", "device-1", "idem-1");

            AgentRuntimeClient.RuntimeResponse response = client.enterprise("POST", "/chat", null,
                    Map.of("message", "hi", "tenant_id", "spoofed"), identity);

            assertTrue(response.isSuccess());
            assertEquals("done", response.body().path("status").asText());
            assertEquals("platform-agent", headers.get().get("app"));
            assertEquals("tenant-1", headers.get().get("tenant"));
            assertEquals("user-1", headers.get().get("user"));
            assertEquals("manager", headers.get().get("role"));
            assertEquals("user-jwt", headers.get().get("platformToken"));
            assertEquals("device-1", headers.get().get("device"));
            assertEquals("idem-1", headers.get().get("idempotency"));
            assertEquals("null", headers.get().get("authorization"));
            assertFalse(headers.get().get("signature").isBlank());
            assertTrue(requestBody.get().contains("spoofed"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void browserCallsNeverReceivePlatformCredentials() throws Exception {
        AtomicReference<Map<String, String>> headers = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/browser/tasks", exchange -> {
            headers.set(Map.of(
                    "token", String.valueOf(exchange.getRequestHeaders().getFirst("X-Platform-Token")),
                    "device", String.valueOf(exchange.getRequestHeaders().getFirst("X-Device-ID")),
                    "idempotency", String.valueOf(exchange.getRequestHeaders().getFirst("Idempotency-Key"))));
            byte[] response = "{\"records\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            InternalSignatureSecretResolver resolver = mock(InternalSignatureSecretResolver.class);
            when(resolver.resolveSecret()).thenReturn(SECRET);
            AgentRuntimeClient client = new AgentRuntimeClient(
                    properties(URI.create("http://127.0.0.1:" + server.getAddress().getPort())), resolver, new ObjectMapper(), new SimpleMeterRegistry());
            client.browser("GET", "/api/v1/browser/tasks", null, null,
                    new AgentIdentity("tenant-1", "user-1", "admin", "user-jwt", "device-1", null));
            assertEquals("null", headers.get().get("token"));
            assertEquals("null", headers.get().get("device"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void retriesOnceWhenTheRequestWasNeverSent() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = runtimeResponse(200, "{\"ok\":true}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new java.net.ConnectException("refused"))
                .thenReturn(response);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        AgentRuntimeClient.RuntimeResponse result = client(httpClient, registry)
                .enterprise("GET", "/capabilities", null, null, identity());

        assertTrue(result.isSuccess());
        verify(httpClient, times(2)).send(any(), any());
        assertEquals(1.0, registry.counter(AgentRuntimeClient.METRIC_RETRIES).count());
    }

    @Test
    void doesNotRetryWhenTheOutcomeIsUnknown() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new java.net.SocketTimeoutException("read timed out"));

        RuntimeCallException error = assertThrows(RuntimeCallException.class,
                () -> client(httpClient, new SimpleMeterRegistry())
                        .enterprise("GET", "/capabilities", null, null, identity()));

        assertTrue(error.isStatusUnknown());
        verify(httpClient, times(1)).send(any(), any());
    }

    @Test
    void connectionFailureAfterRetryIsAKnownFailure() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new java.net.ConnectException("refused"))
                .thenThrow(new java.net.ConnectException("refused"));

        RuntimeCallException error = assertThrows(RuntimeCallException.class,
                () -> client(httpClient, new SimpleMeterRegistry())
                        .enterprise("GET", "/capabilities", null, null, identity()));

        assertFalse(error.isStatusUnknown());
    }

    @Test
    void recordsRuntimeRequestMetrics() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = runtimeResponse(200, "{\"ok\":true}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        client(httpClient, registry).enterprise("POST", "/chat", null, Map.of("message", "hi"), identity());

        assertEquals(1.0, registry.counter(AgentRuntimeClient.METRIC_REQUESTS,
                "runtime", "enterprise", "method", "POST", "outcome", "success").count());
        assertEquals(1, registry.find(AgentRuntimeClient.METRIC_LATENCY).timers().size());
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> runtimeResponse(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    private AgentIdentity identity() {
        return new AgentIdentity("tenant-1", "user-1", "manager", "user-jwt", "device-1", "idem-1");
    }

    /**
     * 上传走二进制签名：签名必须覆盖服务端实际收到的那串字节，否则运行时校验会失败。
     */
    @Test
    void multipartUploadIsSignedOverTheExactBytesTheRuntimeReceives() throws Exception {
        AtomicReference<byte[]> received = new AtomicReference<>();
        AtomicReference<String> contentType = new AtomicReference<>();
        AtomicReference<String> signature = new AtomicReference<>();
        AtomicReference<String> nonce = new AtomicReference<>();
        AtomicReference<String> timestamp = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/knowledge/documents/upload", exchange -> {
            received.set(exchange.getRequestBody().readAllBytes());
            contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            signature.set(exchange.getRequestHeaders().getFirst("X-Signature"));
            nonce.set(exchange.getRequestHeaders().getFirst("X-Nonce"));
            timestamp.set(exchange.getRequestHeaders().getFirst("X-Timestamp"));
            byte[] response = "{\"staged_id\":\"abc\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            InternalSignatureSecretResolver resolver = mock(InternalSignatureSecretResolver.class);
            when(resolver.resolveSecret()).thenReturn(SECRET);
            AgentRuntimeClient client = new AgentRuntimeClient(
                    properties(URI.create("http://127.0.0.1:" + server.getAddress().getPort())),
                    resolver, new ObjectMapper(), new SimpleMeterRegistry());
            AgentIdentity identity = new AgentIdentity("tenant-1", "user-1", "manager", "user-jwt", "device-1", "");

            byte[] payload = "运维手册正文".getBytes(StandardCharsets.UTF_8);
            AgentRuntimeClient.RuntimeResponse response = client.enterpriseMultipart(
                    "/knowledge/documents/upload", "运维手册.pdf", "application/pdf", payload, identity);

            assertTrue(response.isSuccess());
            assertEquals("abc", response.body().path("staged_id").asText());
            assertTrue(contentType.get().startsWith("multipart/form-data; boundary="));

            String body = new String(received.get(), StandardCharsets.UTF_8);
            assertTrue(body.contains("name=\"files\""));
            assertTrue(body.contains("filename*=UTF-8''%E8%BF%90%E7%BB%B4%E6%89%8B%E5%86%8C.pdf"));
            assertTrue(body.contains("运维手册正文"));

            String expected = RuntimeRequestSigner.hmac(
                    RuntimeRequestSigner.canonicalPayload(new RuntimeRequestSigner.SignatureFields(
                            "POST", "/knowledge/documents/upload", "", null,
                            timestamp.get(), nonce.get(), "platform-agent", "tenant-1", "user-1",
                            "manager", RuntimeRequestSigner.sha256("user-jwt"), "device-1", ""),
                            received.get()),
                    SECRET);
            assertEquals(expected, signature.get());
        } finally {
            server.stop(0);
        }
    }

    private AgentRuntimeClient client(HttpClient httpClient, MeterRegistry registry) {        InternalSignatureSecretResolver resolver = mock(InternalSignatureSecretResolver.class);
        when(resolver.resolveSecret()).thenReturn(SECRET);
        return new AgentRuntimeClient(properties(URI.create("http://127.0.0.1:1")), resolver,
                new ObjectMapper(), registry, httpClient);
    }

    private AgentProperties properties(URI baseUrl) {
        return new AgentProperties(baseUrl, baseUrl, "platform-agent", Duration.ofSeconds(1), Duration.ofSeconds(3));
    }
}
