package pl.wishka.common.security;

import java.net.http.HttpClient;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import pl.wishka.common.config.AppProperties;

/**
 * Server-side Turnstile verification ({@code siteverify}). The URL is fixed (Cloudflare), never user-supplied, so the
 * SSRF-safe client isn't needed. If Cloudflare can't be reached the token counts as invalid: the form shows an error
 * and the visitor retries, which is safer than letting bots through.
 */
@Component
public class CloudflareTurnstileVerifier implements TurnstileVerifier {

    private static final Logger log = LoggerFactory.getLogger(CloudflareTurnstileVerifier.class);
    private static final String SITEVERIFY_URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final AppProperties.Turnstile settings;
    private final RestClient client;

    public CloudflareTurnstileVerifier(AppProperties app) {
        this.settings = app.turnstile();
        if (!settings.enabled()) {
            if (settings.required()) {
                throw new IllegalStateException("TURNSTILE_SECRET_KEY is required in this environment");
            }
            log.warn("Turnstile verification is disabled (no TURNSTILE_SECRET_KEY): public forms accept any token");
        }
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(TIMEOUT).build());
        requestFactory.setReadTimeout(TIMEOUT);
        this.client = RestClient.builder().requestFactory(requestFactory).build();
    }

    @Override
    public boolean verify(@Nullable String token, String clientIp) {
        if (!settings.enabled()) {
            return true;
        }
        if (token == null || token.isBlank() || token.length() > 2048) {
            return false;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", settings.secretKey());
        form.add("response", token);
        form.add("remoteip", clientIp);
        try {
            SiteverifyResponse response = client.post()
                    .uri(SITEVERIFY_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(SiteverifyResponse.class);
            return response != null && response.success();
        } catch (RestClientException e) {
            log.warn("Turnstile verification failed: {}", e.getMessage());
            return false;
        }
    }

    record SiteverifyResponse(boolean success) {}
}
