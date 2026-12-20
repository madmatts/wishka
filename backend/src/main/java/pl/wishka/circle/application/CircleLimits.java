package pl.wishka.circle.application;

import java.time.Duration;
import pl.wishka.common.ratelimit.RateLimit;

/** Limits on invitation emails, so a circle can't be used to send mail to arbitrary addresses in bulk. */
final class CircleLimits {

    /** Addresses in one "invite" request (design P4: several addresses, comma or Enter separated). */
    static final int MAX_EMAILS_PER_REQUEST = 10;

    /** Invitation emails (new and resent) one owner may send per day, counted per owner account. */
    static final RateLimit INVITATIONS_PER_OWNER = new RateLimit("circle-invitations", 30, Duration.ofDays(1));

    /** Declined and expired invitations are deleted this long after they expired (they hold a non-user's address). */
    static final Duration STALE_INVITATION_RETENTION = Duration.ofDays(30);

    private CircleLimits() {}
}
