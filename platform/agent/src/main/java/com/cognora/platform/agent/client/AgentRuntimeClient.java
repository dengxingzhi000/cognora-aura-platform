package com.cognora.platform.agent.client;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.agent.config.AgentProperties;
import com.cognora.platform.agent.exception.RuntimeCallException;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.common.rest.signature.InternalSignatureSecretResolver;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class AgentRuntimeClient {

    static final String METRIC_REQUESTS = "agent.runtime.requests";
    static final String METRIC_LATENCY = "agent.runtime.latency";
    static final String METRIC_RETRIES = "agent.runtime.retries";

    private final AgentProperties properties;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final HttpClient httpClient;
    private final String secret;

    @org.springframework.beans.factory.annotation.Autowired
    public AgentRuntimeClient(AgentProperties properties,
                              InternalSignatureSecretResolver secretResolver,
                              ObjectMapper objectMapper,
                              MeterRegistry meterRegistry) {
        this(properties, secretResolver, objectMapper, meterRegistry, defaultHttpClient(properties));
    }

    AgentRuntimeClient(AgentProperties properties,
                       InternalSignatureSecretResolver secretResolver,
                       ObjectMapper objectMapper,
                       MeterRegistry meterRegistry,
                       HttpClient httpClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.httpClient = httpClient;
        this.secret = secretResolver.resolveSecret();
        if (secret.length() < 32) {
            throw new IllegalStateException("API_SECRET_INTERNAL_SERVICE must contain at least 32 characters");
        }
    }

    public RuntimeResponse enterprise(String method, String path, String query, Object body, AgentIdentity identity) {
        return send("enterprise", properties.enterpriseBaseUrl(), method, path, query, body, identity, true);
    }

    public RuntimeResponse browser(String method, String path, String query, Object body, AgentIdentity identity) {
        return send("browser", properties.browserBaseUrl(), method, path, query, body, identity, false);
    }

    public BinaryRuntimeResponse browserBinary(String path, AgentIdentity identity) {
        HttpRequest request = buildRequest(properties.browserBaseUrl(), "GET", path, null, null, identity, false);
        try {
            HttpResponse<byte[]> response = execute("browser", "GET", request,
                    HttpResponse.BodyHandlers.ofByteArray());
            return new BinaryRuntimeResponse(response.statusCode(), response.body(), response.headers().map());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeCallException("Agent runtime call interrupted", Duration.ofSeconds(2), e, true);
        } catch (IOException e) {
            throw new RuntimeCallException("Agent runtime unavailable", properties.readTimeout(), e, statusUnknown(e));
        }
    }

    private RuntimeResponse send(String runtime, URI baseUrl, String method, String path, String query,
                                 Object body, AgentIdentity identity, boolean includePlatformToken) {
        return sendRequest(runtime, method,
                buildRequest(baseUrl, method, path, query, body, identity, includePlatformToken));
    }

    /**
     * 上传透传：浏览器上传的原始字节原样转给运行时，签名覆盖同一份字节。
     */
    public RuntimeResponse enterpriseMultipart(String path, String filename, String contentType,
                                               byte[] payload, AgentIdentity identity) {
        return enterpriseMultipart(path,
                List.of(new MultipartPart(filename, contentType, payload)), identity);
    }

    /** 批量上传：一个请求携带多个 ``files`` 分片。 */
    public RuntimeResponse enterpriseMultipart(String path, List<MultipartPart> parts,
                                               AgentIdentity identity) {
        RawBody raw = multipartBody(parts);
        HttpRequest request = buildRawRequest(properties.enterpriseBaseUrl(), "POST", path, null,
                raw.bytes(), raw.contentType(), identity, true);
        return sendRequest("enterprise", "POST", request);
    }

    private RuntimeResponse sendRequest(String runtime, String method, HttpRequest request) {
        try {
            HttpResponse<String> response = execute(runtime, method.toUpperCase(Locale.ROOT), request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode responseBody = readJson(response.body());
            return new RuntimeResponse(response.statusCode(), responseBody,
                    !"INVALID_RUNTIME_RESPONSE".equals(responseBody.path("code").asText()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeCallException("Agent runtime call interrupted", Duration.ofSeconds(2), e, true);
        } catch (IOException e) {
            throw new RuntimeCallException("Agent runtime unavailable", properties.readTimeout(), e, statusUnknown(e));
        }
    }

    private <T> HttpResponse<T> execute(String runtime, String method, HttpRequest request,
                                       HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {
        Timer.Sample sample = Timer.start(meterRegistry);
        String outcome = "unavailable";
        try {
            HttpResponse<T> response = sendWithRetry(request, handler);
            outcome = outcomeFor(response.statusCode());
            return response;
        } finally {
            sample.stop(Timer.builder(METRIC_LATENCY)
                    .tag("runtime", runtime)
                    .tag("method", method)
                    .register(meterRegistry));
            meterRegistry.counter(METRIC_REQUESTS,
                    "runtime", runtime, "method", method, "outcome", outcome).increment();
        }
    }

    private <T> HttpResponse<T> sendWithRetry(HttpRequest request, HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {
        try {
            return httpClient.send(request, handler);
        } catch (IOException failure) {
            if (!wasNeverSent(failure)) {
                throw failure;
            }
            meterRegistry.counter(METRIC_RETRIES).increment();
            return httpClient.send(request, handler);
        }
    }

    /**
     * True when the failure proves the request never reached the runtime, so one retry is safe
     * even for non-idempotent calls. Read timeouts and connection resets leave the outcome unknown.
     */
    static boolean wasNeverSent(IOException failure) {
        return failure instanceof HttpConnectTimeoutException || failure instanceof ConnectException;
    }

    static boolean statusUnknown(IOException failure) {
        return !wasNeverSent(failure);
    }

    private static String outcomeFor(int status) {
        if (status >= 200 && status < 300) {
            return "success";
        }
        return status == 401 || status == 403 || status >= 500 ? "runtime_error" : "contract_error";
    }

    private static HttpClient defaultHttpClient(AgentProperties properties) {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    private HttpRequest buildRequest(URI baseUrl, String method, String path, String query,
                                     Object body, AgentIdentity identity, boolean includePlatformToken) {
        byte[] raw = body == null ? new byte[0] : writeJson(body).getBytes(StandardCharsets.UTF_8);
        return buildRawRequest(baseUrl, method, path, query, raw, "application/json",
                identity, includePlatformToken);
    }

    /**
     * 按原始字节签名：多部分表单不能先转成 String 再哈希，否则二进制内容会被改坏。
     */
    private HttpRequest buildRawRequest(URI baseUrl, String method, String path, String query,
                                        byte[] rawBody, String contentType,
                                        AgentIdentity identity, boolean includePlatformToken) {
        String normalizedMethod = method.toUpperCase(Locale.ROOT);
        String timestamp = Long.toString(System.currentTimeMillis());
        String nonce = UUID.randomUUID().toString();
        String platformToken = includePlatformToken ? identity.platformToken() : null;
        String tokenHash = platformToken == null || platformToken.isBlank() ? "" : RuntimeRequestSigner.sha256(platformToken);
        String idempotencyKey = identity.idempotencyKey() == null ? "" : identity.idempotencyKey();
        String deviceId = includePlatformToken && identity.deviceId() != null ? identity.deviceId() : "";
        String payload = RuntimeRequestSigner.canonicalPayload(new RuntimeRequestSigner.SignatureFields(
                normalizedMethod, path, query, null, timestamp, nonce,
                properties.internalAppId(), identity.tenantId(), identity.userId(), identity.role(),
                tokenHash, deviceId, idempotencyKey), rawBody);
        String signature = RuntimeRequestSigner.hmac(payload, secret);

        String target = trimTrailingSlash(baseUrl.toString()) + path
                + (query == null || query.isEmpty() ? "" : "?" + query);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(target))
                .timeout(properties.readTimeout())
                .header("Content-Type", contentType)
                .header("Accept", "application/json")
                .header(HttpHeaderConstants.SIGNATURE_APP_ID, properties.internalAppId())
                .header(HttpHeaderConstants.SIGNATURE_TIMESTAMP, timestamp)
                .header(HttpHeaderConstants.SIGNATURE_NONCE, nonce)
                .header(HttpHeaderConstants.SIGNATURE, signature)
                .header(HttpHeaderConstants.TENANT_ID, identity.tenantId())
                .header(HttpHeaderConstants.USER_ID, identity.userId())
                .header(HttpHeaderConstants.USER_ROLE, identity.role());
        if (platformToken != null && !platformToken.isBlank()) {
            builder.header(HttpHeaderConstants.PLATFORM_TOKEN, platformToken);
        }
        if (!deviceId.isBlank()) {
            builder.header(HttpHeaderConstants.DEVICE_ID, deviceId);
        }
        if (!idempotencyKey.isBlank()) {
            builder.header(HttpHeaderConstants.IDEMPOTENCY_KEY, idempotencyKey);
        }

        return switch (normalizedMethod) {
            case "GET" -> builder.GET().build();
            case "POST" -> builder.POST(HttpRequest.BodyPublishers.ofByteArray(rawBody)).build();
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.ofByteArray(rawBody)).build();
            case "DELETE" -> builder.DELETE().build();
            default -> throw new IllegalArgumentException("Unsupported method: " + normalizedMethod);
        };
    }

    private record RawBody(byte[] bytes, String contentType) {
    }

    /** 一个 multipart 文件分片；字段名固定为 ``files``，与运行时端点约定一致。 */
    public record MultipartPart(String filename, String contentType, byte[] payload) {
    }

    /**
     * 组装 multipart/form-data：``filename`` 走 ASCII 兜底，``filename*`` 按 RFC 5987 带 UTF-8，
     * 这样中文文件名不会被 latin-1 解成乱码。
     */
    private static RawBody multipartBody(List<MultipartPart> parts) {
        String boundary = "----cognora" + UUID.randomUUID().toString().replace("-", "");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (MultipartPart part : parts) {
            String name = part.filename() == null || part.filename().isBlank() ? "upload.bin" : part.filename();
            String asciiName = name.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
            String encodedName = java.net.URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
            String head = "--" + boundary + "\r\n"
                    + "Content-Disposition: form-data; name=\"files\"; filename=\"" + asciiName
                    + "\"; filename*=UTF-8''" + encodedName + "\r\n"
                    + "Content-Type: " + (part.contentType() == null || part.contentType().isBlank()
                    ? "application/octet-stream" : part.contentType()) + "\r\n\r\n";
            out.writeBytes(head.getBytes(StandardCharsets.UTF_8));
            out.writeBytes(part.payload());
            out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return new RawBody(out.toByteArray(), "multipart/form-data; boundary=" + boundary);
    }

    private String writeJson(Object body) {
        try {
            return objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Unable to serialize agent request", e);
        }
    }

    private JsonNode readJson(String body) {
        if (body == null || body.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            return node == null ? objectMapper.createObjectNode() : node;
        } catch (JsonProcessingException e) {
            ObjectNode error = objectMapper.createObjectNode();
            error.put("code", "INVALID_RUNTIME_RESPONSE");
            return error;
        }
    }

    private static String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    public record BinaryRuntimeResponse(int status, byte[] body, Map<String, List<String>> headers) {
        public boolean isSuccess() {
            return status >= 200 && status < 300;
        }
    }

    public record RuntimeResponse(int status, JsonNode body, boolean valid) {
        public RuntimeResponse(int status, JsonNode body) {
            this(status, body, true);
        }

        public boolean isSuccess() {
            return valid && status >= 200 && status < 300;
        }
    }
}
