package com.cognora.platform.auth.social;

import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.dto.user.LoginResponse;
import com.cognora.platform.common.response.ApiResponse;
import com.cognora.platform.common.security.util.HttpServletRequestUtils;
import com.cognora.platform.common.security.util.IpUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/auth/oauth2")
public class SocialAuthController {
    private static final String COOKIE = "__Host-cognora-social";
    private final SocialLoginService login;
    private final HttpServletRequestUtils requests;

    SocialAuthController(SocialLoginService login, HttpServletRequestUtils requests) {
        this.login = login;
        this.requests = requests;
    }

    @GetMapping("/providers")
    public ApiResponse<List<String>> providers() {
        return ApiResponse.success(login.providers());
    }

    @GetMapping("/{provider}/authorize")
    public ResponseEntity<Void> authorize(@PathVariable String provider,
                                          @RequestParam(defaultValue = "zh-CN") String locale,
                                          @CookieValue(name = COOKIE, required = false) String browser) {
        SocialLoginService.Authorization auth = login.authorize(provider, locale, browser);
        return redirect(auth.destination(), auth.browser());
    }

    // OAuth 2.0 authorization responses are cross-site top-level GET redirects by design.
    // CSRF is prevented by the single-use state bound to this browser's HttpOnly cookie;
    // the state is checked and consumed atomically in SocialLoginService#callback.
    @GetMapping("/{provider}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable String provider,
            @CookieValue(name = COOKIE, required = false) String browser,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String error,
            HttpServletRequest request) {
        return callback(provider, browser, state, code, error, null, request);
    }

    @PostMapping(value = "/{provider}/callback", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Void> callback(
            @PathVariable String provider,
            @CookieValue(name = COOKIE, required = false) String browser,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String error,
            @RequestParam(name = "user", required = false) String appleUser,
            HttpServletRequest request) {
        URI destination = login.callback(provider, browser, state, code, error, appleUser, IpUtils.getClientIp(request));
        return redirect(destination, null);
    }

    @PostMapping(value = "/exchange", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<LoginResponse>> exchange(
            @CookieValue(name = COOKIE, required = false) String browser,
            @RequestBody ExchangeRequest body,
            HttpServletRequest request) {
        LoginResponse response = login.exchange(browser, body.ticket(), IpUtils.getClientIp(request),
                requests.getDeviceId(request), request.getHeader(HttpHeaders.USER_AGENT),
                request.getHeader(HttpHeaderConstants.TIMEZONE));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(ApiResponse.success(response));
    }

    private static ResponseEntity<Void> redirect(URI destination, String browser) {
        var response = ResponseEntity.status(HttpStatus.FOUND).location(destination)
                .cacheControl(CacheControl.noStore()).header("Referrer-Policy", "no-referrer");
        if (browser != null) {
            // A browser-bound state cookie must be sent on Apple's cross-site form POST.
            ResponseCookie cookie = ResponseCookie.from(COOKIE, browser).secure(true).httpOnly(true)
                    .sameSite("None").path("/").maxAge(SocialAuthStore.STATE_TTL.plus(SocialAuthStore.TICKET_TTL)).build();
            response.header(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        return response.build();
    }

    record ExchangeRequest(String ticket) {}
}
