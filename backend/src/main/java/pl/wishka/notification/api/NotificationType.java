package pl.wishka.notification.api;

/**
 * Every kind of notification Wishka sends. Phase 1 has the account emails, Phase 3b the early-access emails, Phase 4
 * the circle emails, Phase 6 the reservation emails, Phase 7 the list events and the other channels (CLAUDE.md §3).
 */
public enum NotificationType {
    ACCOUNT_VERIFY_EMAIL("verify-email", true, true),
    ACCOUNT_PASSWORD_RESET("password-reset", true, true),
    /** The last email to a deleted account (Phase 8), to the bare address. */
    ACCOUNT_DELETED("account-deleted", true, true),
    /** Double opt-in link for the early-access list (Phase 3b). The recipient has no account. */
    EARLY_ACCESS_CONFIRMATION("early-access-confirm", true, true),
    /** The launch-day invitation, sent once per confirmed address (D-40). Carries a one-click unsubscribe link. */
    EARLY_ACCESS_INVITATION("early-access-invite", true, true),
    /** Invitation to a circle (Phase 4), sent to an address that may have no account yet. Holds the invite link. */
    CIRCLE_INVITATION_RECEIVED("circle-invitation", false, true),
    /** To the circle owner: someone accepted their invitation (Phase 4). */
    CIRCLE_INVITATION_ACCEPTED("circle-invitation-accepted", false, false),

    /** To the members of the circles a list is shared with: the owner put items on it (Phase 7, bundled: D-22). */
    SHARED_LIST_ITEM_ADDED("shared-list-items-added", false, false),

    /** To the members of a circle: the owner shared a list with it (D-48). */
    LIST_SHARED("list-shared", false, false),
    // Phase 6. Everything below goes to the reserver only and never to the item's owner (golden rule 1).
    RESERVATION_CONFIRMED("reservation-confirmed", false, false, true),
    RESERVATION_CANCELLED("reservation-cancelled", false, false, true),
    RESERVATION_DUE_SOON("reservation-due-soon", false, false, true),
    RESERVATION_EXPIRED("reservation-expired", false, false, true),
    /** Holds the asking person's address and message, so the payload is wiped once delivered. */
    RESERVATION_CONFLICT_REQUEST("reservation-conflict-request", false, true, true),
    RESERVED_ITEM_CHANGED("reserved-item-changed", false, false, true),
    RESERVED_ITEM_BOUGHT("reserved-item-bought", false, false, true),
    RESERVED_ITEM_DELETED("reserved-item-deleted", false, false, true),
    /** The owner deleted their account (D-25). Never says whose list it was (D-47). */
    RESERVED_LIST_GONE("reserved-list-gone", false, false, true);

    private final String template;
    private final boolean mandatory;
    private final boolean containsSecrets;
    private final boolean aboutReservation;

    NotificationType(String template, boolean mandatory, boolean containsSecrets) {
        this(template, mandatory, containsSecrets, false);
    }

    NotificationType(String template, boolean mandatory, boolean containsSecrets, boolean aboutReservation) {
        this.template = template;
        this.mandatory = mandatory;
        this.containsSecrets = containsSecrets;
        this.aboutReservation = aboutReservation;
    }

    /** Template base name: {@code templates/email/<template>_<locale>.html} and {@code email-text/…txt}. */
    public String template() {
        return template;
    }

    /** Account emails: only by email, and the user can't opt out of them. All other types follow the preferences. */
    public boolean mandatory() {
        return mandatory;
    }

    /** The payload holds a one-time link or personal data; it's wiped from the outbox once delivered. */
    public boolean containsSecrets() {
        return containsSecrets;
    }

    /** Not even the recipient's address may stay behind: the event is deleted once it's done. */
    public boolean leavesNoTrace() {
        return this == ACCOUNT_DELETED;
    }

    /** Says that an item is reserved: must never reach the item's owner (golden rule 1), see the recipient guard. */
    public boolean aboutReservation() {
        return aboutReservation;
    }
}
