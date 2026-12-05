package pl.wishka.earlyaccess.domain;

/** Life cycle of an early-access sign-up. Unsubscribing deletes the row, so it has no status. */
public enum SignupStatus {
    /** Waiting for the confirm link (double opt-in); deleted when the link expires (D-42). */
    PENDING,
    /** Confirmed; gets the launch invitation (D-40). */
    CONFIRMED,
    /** The invitation has been queued; deleted after the launch date (D-42). */
    INVITED
}
