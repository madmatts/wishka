package pl.wishka.circle.domain;

/** Stored invitation states. A pending invitation past its expiry reads as {@link #EXPIRED} before the job runs. */
public enum InvitationStatus {
    PENDING,
    ACCEPTED,
    DECLINED,
    EXPIRED
}
