package pl.wishka.circle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A registered user in a circle, created by accepting an invitation. {@code invitedEmail} is where the invitation was
 * sent; the user may have joined with another account (D-3).
 */
@Entity
@Table(name = "circle_members")
public class CircleMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "circle_id", nullable = false, updatable = false)
    private long circleId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private long userId;

    @Column(name = "invited_email", length = 254, updatable = false)
    private @Nullable String invitedEmail;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt;

    protected CircleMember() {}

    public CircleMember(long circleId, long userId, @Nullable String invitedEmail, Instant now) {
        this.circleId = circleId;
        this.userId = userId;
        this.invitedEmail = invitedEmail;
        this.joinedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getCircleId() {
        return circleId;
    }

    public long getUserId() {
        return userId;
    }

    public @Nullable String getInvitedEmail() {
        return invitedEmail;
    }

    public Instant getJoinedAt() {
        return joinedAt;
    }
}
