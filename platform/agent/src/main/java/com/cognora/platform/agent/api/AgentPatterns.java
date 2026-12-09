package com.cognora.platform.agent.api;

/**
 * Path and header patterns shared by the agent HTTP endpoints.
 *
 * <p>Kept in the agent module rather than {@code platform/common}: they describe the agent
 * runtime contract, not a platform-wide convention.
 */
public final class AgentPatterns {

    private AgentPatterns() {
    }

    /** Runtime path identifiers (task, approval, prediction, browser task ids). */
    public static final String SAFE_ID = "[A-Za-z0-9._-]+";

    /** Browser artifact identifiers are longer and dash/underscore based. */
    public static final String ARTIFACT_ID = "[A-Za-z0-9_-]{16,128}";

    /** Knowledge document id and version. */
    public static final String DOCUMENT_ID = "[A-Za-z0-9][A-Za-z0-9._-]{0,127}";

    /** Allowed characters of an {@code Idempotency-Key} header value. */
    public static final String IDEMPOTENCY_KEY = "[A-Za-z0-9._:-]+";
}
