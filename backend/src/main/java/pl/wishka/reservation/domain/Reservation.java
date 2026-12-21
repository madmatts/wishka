package pl.wishka.reservation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemSnapshot;

/**
 * One giver's reservation of one item (golden rule 3). {@code CONFIRMED} and {@code FULFILLED} block the item, at most
 * one of them per item ({@code uq_reservations_active}). Keeps the item as it was when reserved, to show what changed.
 */
@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_id", nullable = false, updatable = false)
    private long itemId;

    @Column(name = "user_id", updatable = false)
    private @Nullable Long userId;

    @Column(name = "wishlist_id", updatable = false)
    private @Nullable Long wishlistId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "remind_at")
    private @Nullable Instant remindAt;

    @Column(name = "reserved_at", nullable = false, updatable = false)
    private Instant reservedAt;

    @Column(name = "ended_at")
    private @Nullable Instant endedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_reason", length = 20)
    private @Nullable CancelReason cancelReason;

    @Column(name = "fulfilled_by_owner", nullable = false)
    private boolean fulfilledByOwner;

    @Column(name = "item_name", nullable = false, updatable = false, length = 300)
    private String itemName;

    @Column(name = "item_url", updatable = false, length = 2048)
    private @Nullable String itemUrl;

    @Column(name = "item_description", updatable = false, length = 2000)
    private @Nullable String itemDescription;

    @Column(name = "item_price", updatable = false, precision = 12, scale = 2)
    private @Nullable BigDecimal itemPrice;

    @Column(name = "item_currency", nullable = false, updatable = false, length = 3)
    private String itemCurrency;

    protected Reservation() {}

    public Reservation(ItemSnapshot item, long userId, long wishlistId, Instant now) {
        this.itemId = item.id();
        this.userId = userId;
        this.wishlistId = wishlistId;
        this.status = ReservationStatus.CONFIRMED;
        this.reservedAt = now;
        this.itemName = item.name();
        this.itemUrl = item.url();
        this.itemDescription = item.description();
        this.itemPrice = item.price();
        this.itemCurrency = item.currency();
    }

    /** @param remindAt when to remind the reserver, {@code null} for no reminder */
    public void setDue(Instant dueAt, @Nullable Instant remindAt) {
        this.dueAt = dueAt;
        this.remindAt = remindAt;
    }

    public void reminded() {
        this.remindAt = null;
    }

    public void cancel(CancelReason reason, Instant now) {
        end(ReservationStatus.CANCELLED, now);
        this.cancelReason = reason;
        this.fulfilledByOwner = false;
    }

    public void expire(Instant now) {
        end(ReservationStatus.EXPIRED, now);
    }

    /** The reserver bought it. */
    public void fulfil(Instant now) {
        end(ReservationStatus.FULFILLED, now);
    }

    /** The owner marked the item as received (D-20). */
    public void fulfilByOwner(Instant now) {
        end(ReservationStatus.FULFILLED, now);
        this.fulfilledByOwner = true;
    }

    /** The owner took "received" back: the reservation continues as if nothing happened. */
    public void reopen() {
        this.status = ReservationStatus.CONFIRMED;
        this.endedAt = null;
        this.fulfilledByOwner = false;
    }

    private void end(ReservationStatus newStatus, Instant now) {
        this.status = newStatus;
        this.endedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getItemId() {
        return itemId;
    }

    public @Nullable Long getUserId() {
        return userId;
    }

    public @Nullable Long getWishlistId() {
        return wishlistId;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public @Nullable Instant getEndedAt() {
        return endedAt;
    }

    public @Nullable CancelReason getCancelReason() {
        return cancelReason;
    }

    public boolean isFulfilledByOwner() {
        return fulfilledByOwner;
    }

    public String getItemName() {
        return itemName;
    }

    public @Nullable String getItemUrl() {
        return itemUrl;
    }

    public @Nullable String getItemDescription() {
        return itemDescription;
    }

    public @Nullable BigDecimal getItemPrice() {
        return itemPrice;
    }

    public String getItemCurrency() {
        return itemCurrency;
    }
}
