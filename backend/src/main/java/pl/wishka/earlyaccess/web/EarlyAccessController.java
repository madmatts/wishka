package pl.wishka.earlyaccess.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.config.AppProperties;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.i18n.SupportedLocales;
import pl.wishka.common.ratelimit.IpRateLimiter;
import pl.wishka.common.security.TurnstileVerifier;
import pl.wishka.common.web.ClientIp;
import pl.wishka.earlyaccess.application.EarlyAccessLimits;
import pl.wishka.earlyaccess.application.EarlyAccessProperties;
import pl.wishka.earlyaccess.application.EarlyAccessService;
import pl.wishka.earlyaccess.web.EarlyAccessRequests.SignUpRequest;
import pl.wishka.earlyaccess.web.EarlyAccessRequests.TokenRequest;

/** The public pre-launch page: sign-up (double opt-in), confirmation and unsubscribe (Phase 3b). */
@RestController
@RequestMapping("/api/public/early-access")
public class EarlyAccessController {

    private final EarlyAccessService service;
    private final EarlyAccessProperties properties;
    private final AppProperties app;
    private final TurnstileVerifier turnstile;
    private final IpRateLimiter ipLimiter;

    public EarlyAccessController(
            EarlyAccessService service,
            EarlyAccessProperties properties,
            AppProperties app,
            TurnstileVerifier turnstile,
            IpRateLimiter ipLimiter) {
        this.service = service;
        this.properties = properties;
        this.app = app;
        this.turnstile = turnstile;
        this.ipLimiter = ipLimiter;
    }

    /** What the public pages need before rendering: whether the page is on, the Turnstile key, the footer address. */
    @GetMapping("/config")
    public EarlyAccessConfigResponse config() {
        return new EarlyAccessConfigResponse(
                properties.enabled(), app.turnstile().siteKey(), app.contactEmail());
    }

    /**
     * Always 202 for a valid request, whether the address is new, pending, confirmed or over its limit, so the
     * endpoint doesn't reveal who has signed up. "Send again" on the "check your inbox" page calls it again.
     */
    @PostMapping
    public ResponseEntity<Void> signUp(
            @Valid @RequestBody SignUpRequest body, Locale requestLocale, HttpServletRequest request) {
        if (!properties.enabled()) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
        String ip = ClientIp.of(request);
        ipLimiter.consume(EarlyAccessLimits.SIGNUP_PER_IP, ip);
        if (!turnstile.verify(body.turnstileToken(), ip)) {
            throw new ApiException(ErrorCode.CAPTCHA_FAILED);
        }
        Locale locale = body.locale() != null ? Locale.of(body.locale()) : SupportedLocales.normalize(requestLocale);
        service.signUp(body.email(), locale);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/confirm")
    public ResponseEntity<Void> confirm(@Valid @RequestBody TokenRequest body) {
        service.confirm(body.token());
        return ResponseEntity.noContent().build();
    }

    /** From the "Wypisaliśmy Cię" page. Always 204, also for a link that was already used. */
    @PostMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@Valid @RequestBody TokenRequest body) {
        service.unsubscribe(body.token());
        return ResponseEntity.noContent().build();
    }

    /**
     * RFC 8058 one-click unsubscribe: mail clients {@code POST} {@code List-Unsubscribe=One-Click} as a form to the URL
     * in the {@code List-Unsubscribe} header. No CSRF token (exempted in {@code SecurityConfig}); the token is the
     * authorization.
     */
    @PostMapping(path = "/unsubscribe/one-click", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<Void> oneClickUnsubscribe(@RequestParam("token") String token) {
        if (token.isBlank() || token.length() > 200) {
            throw new ApiException(ErrorCode.BAD_REQUEST);
        }
        service.unsubscribe(token);
        return ResponseEntity.ok().build();
    }

    /**
     * @param turnstileSiteKey {@code null} when Turnstile isn't configured (the form then shows no widget)
     */
    public record EarlyAccessConfigResponse(
            boolean enabled, @Nullable String turnstileSiteKey, String contactEmail) {}
}
