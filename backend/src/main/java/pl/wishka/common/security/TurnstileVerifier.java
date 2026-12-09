package pl.wishka.common.security;

import org.jspecify.annotations.Nullable;

/** Checks a Cloudflare Turnstile token sent by a public form (bot protection on guest endpoints). */
public interface TurnstileVerifier {

    /**
     * @param token the {@code cf-turnstile-response} value from the widget, {@code null} when the form sent none
     * @param clientIp the visitor's IP, forwarded to Cloudflare as an extra signal
     * @return {@code true} when the token is valid, or when verification is disabled (no secret configured)
     */
    boolean verify(@Nullable String token, String clientIp);
}
