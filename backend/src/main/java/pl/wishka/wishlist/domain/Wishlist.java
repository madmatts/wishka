package pl.wishka.wishlist.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import pl.wishka.wishlist.api.Occasion;

/**
 * A named selection from the owner's item pool, with an optional occasion and date and an optional public link. The
 * items on it live in {@link WishlistItem}.
 */
@Entity
@Table(name = "wishlists")
public class Wishlist {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private long ownerId;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private @Nullable Occasion occasion;

    @Column(name = "occasion_label", length = 60)
    private @Nullable String occasionLabel;

    @Column(name = "occasion_date")
    private @Nullable LocalDate occasionDate;

    @Column(name = "share_token", length = 64)
    private @Nullable String shareToken;

    @Column(name = "share_token_created_at")
    private @Nullable Instant shareTokenCreatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Wishlist() {}

    public Wishlist(long ownerId, WishlistDetails details, Instant now) {
        this.ownerId = ownerId;
        this.createdAt = now;
        update(details, now);
    }

    public void update(WishlistDetails details, Instant now) {
        this.name = details.name();
        this.occasion = details.occasion();
        this.occasionLabel = details.occasionLabel();
        this.occasionDate = details.occasionDate();
        this.updatedAt = now;
    }

    /** Sets a new public link token; any previous link stops working. */
    public void replaceShareToken(String token, Instant now) {
        this.shareToken = token;
        this.shareTokenCreatedAt = now;
        this.updatedAt = now;
    }

    public void revokeShareToken(Instant now) {
        if (shareToken != null) {
            this.shareToken = null;
            this.shareTokenCreatedAt = null;
            this.updatedAt = now;
        }
    }

    public void touch(Instant now) {
        this.updatedAt = now;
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

    public @Nullable Occasion getOccasion() {
        return occasion;
    }

    public @Nullable String getOccasionLabel() {
        return occasionLabel;
    }

    public @Nullable LocalDate getOccasionDate() {
        return occasionDate;
    }

    public @Nullable String getShareToken() {
        return shareToken;
    }

    public @Nullable Instant getShareTokenCreatedAt() {
        return shareTokenCreatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
