package pl.wishka.earlyaccess.api;

import java.time.Instant;

/**
 * The early-access period: from the start until the end of the configured launch date ({@code EARLY_ACCESS_LAUNCH_DATE},
 * in {@code Europe/Warsaw}). Accounts created within it are early-access accounts (D-44).
 */
public interface EarlyAccessPeriod {

    /** Whether {@code instant} is before the end of the launch date. */
    boolean includes(Instant instant);
}
