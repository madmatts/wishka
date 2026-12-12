package pl.wishka.wishlist.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One item on one list, at a position. The item itself belongs to the item module and is referenced by id only. */
@Entity
@Table(name = "wishlist_items")
public class WishlistItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "wishlist_id", nullable = false, updatable = false)
    private long wishlistId;

    @Column(name = "item_id", nullable = false, updatable = false)
    private long itemId;

    @Column(nullable = false)
    private int position;

    @Column(name = "added_at", nullable = false, updatable = false)
    private Instant addedAt;

    protected WishlistItem() {}

    public WishlistItem(long wishlistId, long itemId, int position, Instant now) {
        this.wishlistId = wishlistId;
        this.itemId = itemId;
        this.position = position;
        this.addedAt = now;
    }

    public void moveTo(int position) {
        this.position = position;
    }

    public long getWishlistId() {
        return wishlistId;
    }

    public long getItemId() {
        return itemId;
    }

    public int getPosition() {
        return position;
    }

    public Instant getAddedAt() {
        return addedAt;
    }
}
