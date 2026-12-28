package com.cognora.platform.auth.social;

import com.cognora.platform.common.dto.user.LoginResponse;
import com.cognora.platform.common.log.service.ISysAuditLogService;
import com.cognora.platform.common.metrics.BusinessMetrics;
import com.cognora.platform.system.api.SocialAccountDubboService;
import com.cognora.platform.system.api.SocialAccountDubboService.Account;
import com.cognora.platform.system.api.SocialAccountDubboService.Status;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@Slf4j
class SocialLoginService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{43}");

    private final SocialAuthProperties properties;
    private final SocialAuthStore store;
    private final RestClient http;
    private final Map<SocialProvider, NimbusJwtDecoder> decoders = new EnumMap<>(SocialProvider.class);
    private final ObjectMapper json;
    private final SocialSessionIssuer sessions;
    private final ISysAuditLogService audit;
    private final BusinessMetrics metrics;

    @DubboReference(check = false, retries = 0)
    private SocialAccountDubboService socialAccounts;

    SocialLoginService(SocialAuthProperties properties, SocialAuthStore store, ObjectMapper json,
                       SocialSessionIssuer sessions, ISysAuditLogService audit, BusinessMetrics metrics) {
        this.properties = properties;
        this.store = store;
        this.json = json;
        this.sessions = sessions;
        this.audit = audit;
        this.metrics = metrics;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4)).build());
        factory.setReadTimeout(Duration.ofSeconds(6));
        http = RestClient.builder().requestFactory(factory).build();
        for (SocialProvider provider : SocialProvider.values()) {
            decoders.put(provider, NimbusJwtDecoder.withJwkSetUri(provider.jwksUri)
                    .restOperations(new RestTemplate(factory)).build());
        }
    }

    List<String> providers() {
        return Arrays.stream(SocialProvider.values()).filter(this::enabled).map(SocialProvider::id).toList();
    }

    Authorization authorize(String providerId, String locale, String browserCookie) {
        SocialProvider provider = requireProvider(providerId);
        String browser = validKey(browserCookie) ? browserCookie : randomKey();
        String state = randomKey();
        String nonce = randomKey();
        String verifier = randomKey();
        String language = "en-US".equals(locale) ? "en-US" : "zh-CN";
        store.saveState(browser, state, new SocialAuthStore.State(provider, nonce, verifier, language, properties.tenantId()));
        String challenge = BASE64.encodeToString(DigestUtils.sha256(verifier));
        URI destination = provider.authorizationUri(provider.client(properties), state, nonce, challenge);
        return new Authorization(browser, destination);
    }

    URI callback(String providerId, String browser, String state, String code, String error, String appleUser, String ip) {
        SocialProvider provider = requireProvider(providerId);
        SocialAuthStore.State saved = validKey(browser) && validKey(state) ? store.consumeState(browser, state) : null;
        if (saved == null || saved.provider() != provider || !saved.tenantId().equals(properties.tenantId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid social login state");
        }

        UriComponentsBuilder redirect = UriComponentsBuilder.fromUri(properties.frontendBaseUrl())
                .pathSegment(saved.locale(), "auth", "callback");
        if (StringUtils.hasText(error) || !StringUtils.hasText(code) || code.length() > 4096) {
            return redirect.queryParam("error", "authorization_failed").build().toUri();
        }

        try {
            String name = provider == SocialProvider.APPLE ? appleName(appleUser) : null;
            SocialProvider.Profile profile = provider.exchange(http, decoders.get(provider), provider.client(properties),
                    code, saved.nonce(), saved.verifier(), name);
            Account account = socialAccounts.bind(saved.tenantId(), provider.id(), profile.subject(), profile.verifiedEmail(),
                    profile.name(), profile.picture(), properties.autoProvision());
            if (account.getStatus() != Status.ACTIVE) {
                recordFailure(provider, ip);
                return redirect.queryParam("error", account.getStatus().name().toLowerCase(Locale.ROOT))
                        .build().toUri();
            }

            String ticket = randomKey();
            store.saveTicket(browser, ticket, new SocialAuthStore.Ticket(provider, profile.subject(),
                    account.getUserId(), saved.tenantId()));
            return redirect.queryParam("ticket", ticket).build().toUri();
        } catch (RuntimeException ex) {
            log.warn("Social login callback failed for {} ({})", provider.id(), ex.getClass().getSimpleName());
            recordFailure(provider, ip);
            return redirect.queryParam("error", "authorization_failed").build().toUri();
        }
    }

    LoginResponse exchange(String browser, String ticket, String ip, String device, String userAgent, String timezone) {
        SocialAuthStore.Ticket saved = validKey(browser) && validKey(ticket) ? store.consumeTicket(browser, ticket) : null;
        if (saved == null || !enabled(saved.provider()) || !saved.tenantId().equals(properties.tenantId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired social login ticket");
        }
        Account account = socialAccounts.findActive(saved.tenantId(), saved.provider().id(),
                saved.subject(), saved.userId());
        return sessions.issue(account, saved.provider(), saved.tenantId(), ip, device, userAgent, timezone);
    }

    private void recordFailure(SocialProvider provider, String ip) {
        audit.recordLoginFailure(null, ip, "Social login failed: " + provider.id());
        metrics.recordLoginAttempt(false, provider.id());
    }

    private boolean enabled(SocialProvider provider) {
        SocialAuthProperties.Client client = provider.client(properties);
        return properties.available() && client != null && client.configured();
    }

    private SocialProvider requireProvider(String id) {
        return Arrays.stream(SocialProvider.values()).filter(p -> p.id().equals(id) && enabled(p))
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private String appleName(String user) {
        if (!StringUtils.hasText(user) || user.length() > 4096) {
            return null;
        }
        try {
            var name = json.readTree(user).path("name");
            var firstNameNode = name.path("firstName");
            var lastNameNode = name.path("lastName");
            String firstName = (firstNameNode.isMissingNode() || firstNameNode.isNull()) ? "" : (firstNameNode.textValue() == null ? "" : firstNameNode.textValue());
            String lastName = (lastNameNode.isMissingNode() || lastNameNode.isNull()) ? "" : (lastNameNode.textValue() == null ? "" : lastNameNode.textValue());
            String fullName = (firstName + " " + lastName).strip();
            return fullName.isEmpty() ? null : fullName;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static boolean validKey(String value) {
        return value != null && KEY.matcher(value).matches();
    }

    private static String randomKey() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return BASE64.encodeToString(bytes);
    }

    record Authorization(String browser, URI destination) {}
}
