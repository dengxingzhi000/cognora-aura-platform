package com.cognora.platform.common.security.config;

import com.cognora.platform.common.security.util.RequestPathMatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the exemption classification of the ecom-live realtime Phase 1 endpoints.
 *
 * <ul>
 *   <li>{@code POST /api/v1/live/rooms/{roomId}/ws-ticket} is buyer self-service: it still
 *       requires a JWT, so it belongs in {@code exemptPaths} (no permission code) and must
 *       never be listed as an internal-signature route.</li>
 *   <li>{@code POST /api/v1/live/rooms/{roomId}/messages/internal} is a service-to-service
 *       channel with no user JWT: it belongs in {@code internalSignaturePaths} only, never in
 *       {@code exemptPaths} (that would let anyone write chat messages without an HMAC).</li>
 * </ul>
 *
 * <p>Deliberately does not start a Spring context; it inspects the default values that
 * {@code ApiAccessControlFilter} / {@code InternalEndpointSignatureFilter} load at runtime and
 * that the Python drift checker mirrors.
 */
class ApiAccessControlLivePathsTest {

    private static final String WS_TICKET = "/api/v1/live/rooms/*/ws-ticket";
    private static final String MESSAGES_INTERNAL = "/api/v1/live/rooms/*/messages/internal";
    private static final String TIP_PAID = "/api/v1/live/tips/*/paid";

    private final ApiAccessControlProperties properties = new ApiAccessControlProperties();

    @Test
    @DisplayName("ws-ticket 是买家自助端点：只进 exemptPaths，不登记权限码")
    void wsTicketIsBuyerSelfServiceExemptPath() {
        assertThat(properties.getExemptPaths()).contains(WS_TICKET);
    }

    @Test
    @DisplayName("messages/internal 是服务间 HMAC 通道：只进 internalSignaturePaths")
    void messagesInternalIsInternalSignaturePath() {
        assertThat(properties.getInternalSignaturePaths()).contains(MESSAGES_INTERNAL);
        assertThat(properties.getExemptPaths()).doesNotContain(MESSAGES_INTERNAL);
    }

    @Test
    @DisplayName("ws-ticket 不能被当作内部签名通道，它需要用户 JWT")
    void wsTicketIsNotAnInternalSignaturePath() {
        assertThat(properties.getInternalSignaturePaths()).doesNotContain(WS_TICKET);
    }

    @Test
    @DisplayName("既有打赏支付回写仍留在 internalSignaturePaths")
    void liveTipPaidStaysInternalSignaturePath() {
        assertThat(properties.getInternalSignaturePaths()).contains(TIP_PAID);
    }

    @Test
    @DisplayName("真实请求路径按清单规则匹配到预期的豁免/验签通道")
    void concretePathsMatchTheConfiguredRules() {
        String ticketPath = "/api/v1/live/rooms/930000000000000301/ws-ticket";
        String internalPath = "/api/v1/live/rooms/930000000000000301/messages/internal";

        assertTrue(RequestPathMatcher.matches(ticketPath, properties.getExemptPaths()));
        assertFalse(RequestPathMatcher.matches(ticketPath, properties.getInternalSignaturePaths()));
        assertTrue(RequestPathMatcher.matches(internalPath, properties.getInternalSignaturePaths()));
        assertFalse(RequestPathMatcher.matches(internalPath, properties.getExemptPaths()));
        assertFalse(RequestPathMatcher.matches(internalPath, properties.getWhitelist()));
    }
}
