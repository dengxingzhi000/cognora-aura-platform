package com.cognora.platform.agent.client;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * HMAC-SHA256-V3 signing for agent-runtime requests.
 *
 * <p>The canonical payload is shared with the Python runtimes, so its field order and encoding are
 * a wire contract: every signed field is newline-delimited, the query is sorted and the body is
 * hashed. The fixed vectors in {@code RuntimeRequestSignerTest} pin the bytes.
 */
final class RuntimeRequestSigner {

    private static final String SIGNATURE_ALGORITHM = "HmacSHA256";

    private RuntimeRequestSigner() {
    }

    record SignatureFields(String method, String path, String query, String body,
                           String timestamp, String nonce, String appId, String tenantId,
                           String userId, String role, String tokenHash, String deviceId,
                           String idempotencyKey) {
    }

    static String canonicalPayload(SignatureFields fields) {
        return canonicalPayload(fields, sha256(fields.body() == null ? "" : fields.body()));
    }

    /**
     * Binary overload: multipart bodies cannot survive a String round trip, so the digest is
     * computed over the exact bytes the runtime will receive.
     */
    static String canonicalPayload(SignatureFields fields, byte[] body) {
        return canonicalPayload(fields, sha256(body == null ? new byte[0] : body));
    }

    private static String canonicalPayload(SignatureFields fields, String bodyHash) {
        String query = fields.query() == null ? "" : fields.query();
        String[] signedFields = {
                fields.method(), fields.path(), query, fields.timestamp(), fields.nonce(), fields.appId(),
                fields.tenantId(), fields.userId(), fields.role(), fields.tokenHash(), fields.deviceId(),
                fields.idempotencyKey()
        };
        for (String field : signedFields) {
            if (field == null) {
                throw new IllegalArgumentException("Internal signature fields must not be null");
            }
            if (field.indexOf('\n') >= 0 || field.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("Internal signature fields must not contain newlines");
            }
        }
        return String.join("\n",
                fields.method().toUpperCase(Locale.ROOT),
                fields.path(),
                canonicalQuery(query),
                bodyHash,
                fields.timestamp(),
                fields.nonce(),
                fields.appId(),
                fields.tenantId(),
                fields.userId(),
                fields.role(),
                fields.tokenHash(),
                fields.deviceId(),
                fields.idempotencyKey()) + "\n";
    }

    static String canonicalQuery(String query) {
        if (query == null || query.isEmpty()) {
            return "";
        }
        return Arrays.stream(query.split("&"))
                .filter(part -> !part.isEmpty())
                .sorted()
                .collect(Collectors.joining("&"));
    }

    static String hmac(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance(SIGNATURE_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), SIGNATURE_ALGORITHM));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Unable to sign agent runtime request", e);
        }
    }

    static String sha256(String value) {
        return sha256(value.getBytes(StandardCharsets.UTF_8));
    }

    static String sha256(byte[] value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}
