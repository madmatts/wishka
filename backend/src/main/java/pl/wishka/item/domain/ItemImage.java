package pl.wishka.item.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A stored item photo: {@code ${IMAGE_STORAGE_PATH}/{id}.jpg}, already resized and stripped of metadata. */
@Entity
@Table(name = "item_images")
public class ItemImage {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private long ownerId;

    @Column(nullable = false)
    private int width;

    @Column(nullable = false)
    private int height;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(name = "source_url", length = 2048)
    private @Nullable String sourceUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ItemImage() {}

    public ItemImage(
            UUID id, long ownerId, int width, int height, int sizeBytes, @Nullable String sourceUrl, Instant now) {
        this.id = id;
        this.ownerId = ownerId;
        this.width = width;
        this.height = height;
        this.sizeBytes = sizeBytes;
        this.sourceUrl = sourceUrl == null || sourceUrl.length() <= 2048 ? sourceUrl : null;
        this.createdAt = now;
    }

    public UUID getId() {
        return id;
    }

    public long getOwnerId() {
        return ownerId;
    }
}
