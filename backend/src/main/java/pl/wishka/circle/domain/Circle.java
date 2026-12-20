package pl.wishka.circle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/**
 * One owner's private audience (CLAUDE.md §1.2). At most {@link #MAX_PER_OWNER} per owner, enforced by the service and
 * by a database trigger. Members live in {@link CircleMember}, open invitations in {@link Invitation}.
 */
@Entity
@Table(name = "circles")
public class Circle {

    /** Also hard-coded in the {@code circles_enforce_limit} trigger (V8). */
    public static final int MAX_PER_OWNER = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private long ownerId;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Circle() {}

    public Circle(long ownerId, String name, Instant now) {
        this.ownerId = ownerId;
        this.name = name;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void rename(String name, Instant now) {
        this.name = name;
        this.updatedAt = now;
    }

    public boolean isOwnedBy(long userId) {
        return ownerId == userId;
    }

    public Long getId() {
        return id;
    }

    public long getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
