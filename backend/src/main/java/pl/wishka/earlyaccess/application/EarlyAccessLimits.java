package pl.wishka.earlyaccess.application;

import java.time.Duration;
import pl.wishka.common.ratelimit.RateLimit;

/** Rate limits of the public sign-up form (D-10): per IP in memory, per email in the database. */
public final class EarlyAccessLimits {

    public static final RateLimit SIGNUP_PER_IP = new RateLimit("early-access-ip", 10, Duration.ofHours(1));
    /** Confirmation emails per address; over the limit the form still answers 202 but sends nothing. */
    public static final RateLimit CONFIRMATION_PER_EMAIL =
            new RateLimit("early-access-confirm", 3, Duration.ofHours(24));

    private EarlyAccessLimits() {}
}
