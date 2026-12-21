package pl.wishka.item.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;
import pl.wishka.item.api.ItemStatus;

/**
 * Something the owner would like. Lives in the owner's pool; lists (Phase 3) are selections from it. The item knows
 * nothing about reservations (module boundary, golden rule 1).
 */
@Entity
@Table(name = "items")
public class Item {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private long ownerId;

    @Column(nullable = false, length = 300)
    private String name;

    @Column(length = 2048)
    private @Nullable String url;

    @Column(name = "image_id")
    private @Nullable UUID imageId;

    @Column(length = 2000)
    private @Nullable String description;

    @Column(precision = 12, scale = 2)
    private @Nullable BigDecimal price;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ItemPriority priority;

    @Column(length = 1000)
    private @Nullable String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ItemStatus status;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Item() {}

    public Item(long ownerId, ItemDetails details, Instant now) {
        this.ownerId = ownerId;
        this.status = ItemStatus.ACTIVE;
        this.statusChangedAt = now;
        this.createdAt = now;
        apply(details, now);
    }

    /**
     * Replaces the editable fields.
     *
     * @return {@code true} when a field givers rely on changed: name, link, price or the words of the description (D-20)
     */
    public boolean update(ItemDetails details, Instant now) {
        boolean significant = !Objects.equals(name, details.name())
                || !Objects.equals(url, details.url())
                || !samePrice(price, details.price())
                || !Objects.equals(currency, details.currency())
                || !sameWords(description, details.description());
        apply(details, now);
        return significant;
    }

    /** @return the previous status */
    public ItemStatus changeStatus(ItemStatus newStatus, Instant now) {
        ItemStatus previous = status;
        if (previous != newStatus) {
            status = newStatus;
            statusChangedAt = now;
            updatedAt = now;
        }
        return previous;
    }

    private void apply(ItemDetails details, Instant now) {
        this.name = details.name();
        this.url = details.url();
        this.imageId = details.imageId();
        this.description = details.description();
        this.price = details.price();
        this.currency = details.currency();
        this.priority = details.priority();
        this.note = details.note();
        this.updatedAt = now;
    }

    private static boolean samePrice(@Nullable BigDecimal a, @Nullable BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    /** Punctuation, spacing and upper or lower case aren't a substantial change (D-20). */
    private static boolean sameWords(@Nullable String a, @Nullable String b) {
        return words(a).equals(words(b));
    }

    private static String words(@Nullable String text) {
        return text == null
                ? ""
                : text.toLowerCase(Locale.ROOT)
                        .replaceAll("[^\\p{L}\\p{N}]+", " ")
                        .strip();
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

    public @Nullable String getUrl() {
        return url;
    }

    public @Nullable UUID getImageId() {
        return imageId;
    }

    public @Nullable String getDescription() {
        return description;
    }

    public @Nullable BigDecimal getPrice() {
        return price;
    }

    public String getCurrency() {
        return currency;
    }

    public ItemPriority getPriority() {
        return priority;
    }

    public @Nullable String getNote() {
        return note;
    }

    public ItemStatus getStatus() {
        return status;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
