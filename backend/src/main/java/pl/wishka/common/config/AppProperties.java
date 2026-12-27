package pl.wishka.common.config;

import jakarta.validation.constraints.NotBlank;
import java.net.URI;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Environment-specific application settings. The product name and domain are configuration, never literals in code
 * (see CLAUDE.md "Naming and branding").
 *
 * @param name product name shown to users ("Wishka"), never translated
 * @param baseUrl absolute URL used for every link we generate (emails, push, share links)
 * @param mailFrom sender address for outgoing email
 * @param imageStoragePath directory where downloaded item images are stored
 * @param google Google login client; login with Google is enabled only when both values are set
 * @param contactEmail public contact address (shown in the footer of public pages)
 * @param turnstile Cloudflare Turnstile keys (bot protection on public forms)
 * @param push VAPID keys for Web Push; push is offered only when all three values are set
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotBlank String name,
        URI baseUrl,
        @NotBlank String mailFrom,
        @NotBlank String imageStoragePath,
        Google google,
        @NotBlank String contactEmail,
        Turnstile turnstile,
        Push push) {

    public record Google(
            @Nullable String clientId, @Nullable String clientSecret) {

        public boolean enabled() {
            return clientId != null && !clientId.isBlank() && clientSecret != null && !clientSecret.isBlank();
        }
    }

    /**
     * Web Push identification (VAPID).
     *
     * @param publicKey uncompressed P-256 point, base64url; browsers subscribe with it
     * @param privateKey base64url; changing the pair invalidates every existing subscription
     * @param subject {@code mailto:} or {@code https:} contact for the push services
     */
    public record Push(
            @Nullable String publicKey,
            @Nullable String privateKey,
            @Nullable String subject) {

        public boolean enabled() {
            return isSet(publicKey) && isSet(privateKey) && isSet(subject);
        }

        private static boolean isSet(@Nullable String value) {
            return value != null && !value.isBlank();
        }
    }

    /**
     * Cloudflare Turnstile. Verification is skipped when the secret is empty (local dev without keys); with
     * {@code required} (prod) an empty secret stops the application from starting.
     */
    public record Turnstile(
            @Nullable String siteKey, @Nullable String secretKey, boolean required) {

        public boolean enabled() {
            return secretKey != null && !secretKey.isBlank();
        }
    }
}
