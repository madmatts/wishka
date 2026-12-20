package pl.wishka.circle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * An invitation to a circle, sent to an email address. The link holds a single-use bearer token: whoever opens it
 * first may accept with any account (D-3). Only the token's hash is stored (D-12).
 */
@Entity
@Table(name = "invitations")
public class Invitation {

    /** D-4. */
    public static final Duration VALIDITY = Duration.ofDays(7);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "circle_id", nullable = false, updatable = false)
    private long circleId;

    @Column(nullable = false, length = 254, updatable = false)
    private String email;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InvitationStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "responded_at")
    private @Nullable Instant respondedAt;

    @Column(name = "accepted_by_user_id")
    private @Nullable Long acceptedByUserId;

    protected Invitation() {}

    public Invitation(long circleId, String email, String tokenHash, Instant now) {
        this.circleId = circleId;
        this.email = email;
        this.createdAt = now;
        renew(tokenHash, now);
    }

    /** New token and a fresh 7-day window; the previous link stops working. Used by resend and by re-inviting. */
    public void renew(String tokenHash, Instant now) {
        this.tokenHash = tokenHash;
        this.status = InvitationStatus.PENDING;
        this.sentAt = now;
        this.expiresAt = now.plus(VALIDITY);
        this.respondedAt = null;
    }

    /** The state as the user sees it: a pending invitation past its expiry is expired even before the job runs. */
    public InvitationStatus effectiveStatus(Instant now) {
        return status == InvitationStatus.PENDING && !now.isBefore(expiresAt) ? InvitationStatus.EXPIRED : status;
    }

    public void accept(long userId, Instant now) {
        this.status = InvitationStatus.ACCEPTED;
        this.acceptedByUserId = userId;
        this.respondedAt = now;
    }

    public void decline(Instant now) {
        this.status = InvitationStatus.DECLINED;
        this.respondedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getCircleId() {
        return circleId;
    }

    public String getEmail() {
        return email;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
