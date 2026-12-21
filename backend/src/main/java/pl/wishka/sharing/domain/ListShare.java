package pl.wishka.sharing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One list shown to one circle. Both belong to the same owner. Removed by the database with either side (V10). */
@Entity
@Table(name = "list_shares")
public class ListShare {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "wishlist_id", nullable = false, updatable = false)
    private long wishlistId;

    @Column(name = "circle_id", nullable = false, updatable = false)
    private long circleId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ListShare() {}

    public ListShare(long wishlistId, long circleId, Instant now) {
        this.wishlistId = wishlistId;
        this.circleId = circleId;
        this.createdAt = now;
    }

    public long getWishlistId() {
        return wishlistId;
    }

    public long getCircleId() {
        return circleId;
    }
}
