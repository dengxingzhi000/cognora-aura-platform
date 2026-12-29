package com.cognora.platform.common.security.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "cognora.security.api-filter")
@Data
public class ApiAccessControlProperties {

    private boolean enabled = true;
    private List<String> whitelist = new ArrayList<>(List.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/api/auth/oauth2/**",
            "/actuator/health"
    ));

    /**
     * Endpoints that never need a permission lookup: public authentication entry points,
     * internally signed service-to-service channels, payment channels and framework endpoints.
     * Values are Ant-style patterns ({@code **} wildcard) or exact paths, matched after
     * normalising the request path (matrix parameters, percent decoding, trailing slash).
     */
    private List<String> exemptPaths = new ArrayList<>(List.of(
            "/api/auth/logout",
            "/oauth2/logout",
            "/api/auth/userinfo",
            // 会话自助端点：目标用户只从访问令牌解析，控制器拒绝任何 userId 入参，
            // 因此不需要角色权限码；强制登记反而会挡住普通用户管理自己的会话。
            "/api/auth/sessions",
            "/api/auth/sessions/**",
            // 个人资料与密码自助端点：userId 只从令牌取，字段白名单由 DTO 约束。
            "/api/system/users/me",
            "/api/system/users/me/avatar",
            "/api/system/users/change-password",
            // 2FA 自助端点：目标用户只从访问令牌解析。
            "/api/auth/2fa/**",
            "/api/auth/webauthn/credentials/health",
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/sys-audit-log",
            "/api/v1/inventory/reservation/**",
            "/sys-notification-audit/**",
            "/api/v1/payments",
            "/api/v1/refunds",
            "/api/v1/payments/callback/**",
            "/actuator/**",
            "/v3/api-docs/**",
            "/swagger-ui/**",
            "/api/public/**",
            "/error",
            // 自助端点：登录用户操作自己的资源，归属校验由控制器内的 OwnershipGuard 完成
            // (PR-C)。它们不承担角色权限语义，强制登记反而会挡住普通会员。
            "/api/v1/mall/cart",
            "/api/v1/mall/cart/**",
            "/api/v1/mall/products/**/reviews",
            "/api/v1/mall/reviews",
            "/api/v1/mall/reviews/**",
            // 收藏、浏览足迹与前台上架商品详情同样是会员自助读：userId 只从令牌取，
            // 商品展示副本是公开可读的前台数据。
            "/api/v1/mall/favorites/**",
            "/api/v1/mall/history/**",
            "/api/v1/mall/product-display/product/**",
            "/api/v1/members/**",
            "/api/v1/promotions/**",
            "/sys-user-notification",
            "/sys-user-notification/**",
            "/sys-user-notification-preference",
            "/sys-user-notification-preference/**",
            // 公开检索（无需权限）；个人化结果内部按登录态取 userId 并做归属校验
            "/api/v1/search/products",
            "/api/v1/search/products/**",
            // 支付自助操作：支付单/退款单的所有者由登录态决定，审批类端点仍在权限目录内
            "/api/v1/payments/create",
            "/api/v1/payments/*",
            "/api/v1/payments/*/cancel",
            "/api/v1/payments/refunds",
            "/api/v1/payments/refunds/*",
            // 直播买家自助：进入/点赞/弹幕/打赏/评价都只操作当前登录用户自己的数据，
            // 房间与商品是前台可读数据；管理端端点使用 /rooms/page、/gifts/**、
            // /reviews/**、/tips/page 等独立路径，仍走权限目录。
            "/api/v1/live/rooms/*/detail",
            "/api/v1/live/rooms/*/view",
            "/api/v1/live/rooms/*/like",
            "/api/v1/live/rooms/*/messages",
            // 直播实时通道的 WS 票据：只给当前登录买家签发（仍需要 JWT，登录态由
            // JwtAuthenticationFilter 校验），票据绑定房间与用户，不承担角色权限语义。
            "/api/v1/live/rooms/*/ws-ticket",
            "/api/v1/live/rooms/*/reviews",
            "/api/v1/live/rooms/*/reviews/*",
            "/api/v1/live/rooms/*/tips",
            "/api/v1/live/rooms/*/tips/rank",
            "/api/v1/live/tips/*",
            "/api/v1/live/live-products/*/click",
            "/api/v1/live/gift-catalog"
    ));

    /**
     * 显式排除项：即使命中 {@link #exemptPaths} 的 Ant 通配符，也仍然走权限校验。
     *
     * <p>用于解决同一层级通配符无法区分「变量段」与「字面量段」的冲突，例如
     * {@code /api/v1/payments/*} 会匹配 {@code /api/v1/payments/page}，但分页属于后台
     * 管理端点，必须保留权限校验。
     */
    private List<String> exemptPathExclusions = new ArrayList<>(List.of(
            "/api/v1/payments/page",
            "/api/v1/payments/refunds/page",
            // 打赏分页是管理端端点；豁免清单里的 /api/v1/live/tips/* 只用于打赏人查自己的单。
            "/api/v1/live/tips/page"
    ));

    /**
     * Endpoints that must carry a valid service-to-service HMAC signature. Entries without a
     * {@code *} wildcard are exact paths; {@code **} entries are Ant patterns.
     */
    private List<String> internalSignaturePaths = new ArrayList<>(List.of(
            "/api/v1/inventory/reservation/**",
            "/sys-notification-audit/**",
            "/api/v1/payments",
            "/api/v1/refunds",
            // 认证服务回写最后登录信息：只允许带服务间 HMAC 签名的调用。
            "/api/system/users/*/update-login",
            // 认证服务管理员会话端点：只允许 scm-system 通过服务间签名调用。
            "/api/auth/admin/users/**",
            // 业务服务的 ApiAccessControlFilter 逐请求查询 URL 权限；调用方（common/web 的
            // RestClient）已统一带服务间 HMAC 签名。该端点属于纯内部通道，不登记权限目录，
            // 否则默认拒绝策略会把它挡掉，导致所有业务接口 fail-closed 返回 503。
            "/api/system/permissions/find-by-url",
            // 访问令牌不再内嵌权限清单（内嵌后 token 约 26KB，超过浏览器单 cookie 上限），
            // 改由 JwtAuthenticationFilter 逐请求解析用户权限。这条同样是纯内部通道，
            // 只允许带服务间 HMAC 签名的调用；不登记权限目录否则会被默认拒绝策略挡掉。
            "/api/system/permissions/user/**",
            // platform-inventory 的补货计算读取采购在途量，用于 available+inTransit 的
            // 触发判定。纯服务间只读通道，不登记用户权限码；必须验签而不是放进
            // exemptPaths，否则任何人都能拉取全租户采购在途。
            "/api/v1/pur-order/in-transit",
            // 订单中心的「支付成功」回写：唯一合法调用方是 ecom-payment 在渠道验签通过之后。
            // 只认服务间 HMAC 签名，浏览器与任意登录用户都进不来——在此之前该口径是
            // 「任意登录用户传一个 paymentNo 就能把订单置为已支付」。
            "/api/v1/orders/*/pay",
            // 直播打赏的「支付成功」回写：同样只允许 ecom-payment 验签后带签名调用，
            // 否则任何人都能把一笔待支付打赏标记为已支付并累计主播收益。
            "/api/v1/live/tips/*/paid",
            // 直播实时互动消息的内部写入通道：由业务服务完成房间与用户校验后带服务间
            // HMAC 签名调用，调用方没有用户 JWT；不登记用户权限码，也不放进 exemptPaths，
            // 否则任何人都能伪造他人身份写入弹幕。
            "/api/v1/live/rooms/*/messages/internal"
    ));

    /**
     * 双身份端点：满足其一即可放行——合法服务间签名，或当前登录用户持有
     * {@link #signatureOrPermissionCode}。用于搜索索引这类既有后台管理页直呼、
     * 又存在服务间调用方的端点。两者都不满足 → 403。
     */
    private List<String> signatureOrPermissionPaths = new ArrayList<>(List.of(
            "/api/v1/search/index/**"
    ));

    /** 双身份端点的前端权限码（需在 sys_permission 登记，见 seed 021）。 */
    private String signatureOrPermissionCode = "search:index:manage";

    /**
     * 已登录用户访问「权限目录中不存在的 URL」时的处置策略。
     *
     * <p>{@link UnregisteredEndpointPolicy#REPORT_ONLY} 只记录 WARN 与指标，不拦截，用于切换
     * 默认拒绝前的观测期；{@link UnregisteredEndpointPolicy#DENY} 返回 403 与
     * {@code API_NOT_REGISTERED}。默认 DENY：上线前已确认存量端点全部登记或显式豁免。
     */
    private UnregisteredEndpointPolicy unregisteredEndpointPolicy = UnregisteredEndpointPolicy.DENY;

    public enum UnregisteredEndpointPolicy {
        REPORT_ONLY,
        DENY
    }

    private boolean logEffectiveRulesOnStartup = true;
    private List<String> bypassPaths = new ArrayList<>();
    private List<String> bypassRoles = new ArrayList<>();
    private List<String> bypassPermissions = new ArrayList<>();
    private List<String> bypassUsers = new ArrayList<>();
    private CircuitBreakerProperties circuitBreaker = new CircuitBreakerProperties();

    @Data
    public static class CircuitBreakerProperties {
        private boolean enabled = true;
        private int failureThreshold = 3;
        private Duration openDuration = Duration.ofSeconds(60);
        private boolean bypassOnOpen = true;
        private boolean forceOpen = false;
    }
}
