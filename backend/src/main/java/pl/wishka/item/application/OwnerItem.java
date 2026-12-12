package pl.wishka.item.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.api.OwnerItemResponse;
import pl.wishka.item.domain.Item;

/**
 * An item as its owner sees it: everything they entered, including the private note. There is deliberately no
 * reservation field of any kind here (golden rule 1); giver views get their own type in Phase 5.
 */
public record OwnerItem(
        long id,
        String name,
        @Nullable String url,
        @Nullable UUID imageId,
        @Nullable String description,
        @Nullable BigDecimal price,
        String currency,
        ItemPriority priority,
        @Nullable String note,
        ItemStatus status,
        Instant statusChangedAt,
        Instant createdAt,
        Instant updatedAt) {

    static OwnerItem from(Item item) {
        return new OwnerItem(
                item.getId(),
                item.getName(),
                item.getUrl(),
                item.getImageId(),
                item.getDescription(),
                item.getPrice(),
                item.getCurrency(),
                item.getPriority(),
                item.getNote(),
                item.getStatus(),
                item.getStatusChangedAt(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }

    /** The JSON shape the owner gets: the photo as its public URL instead of the image id. */
    public OwnerItemResponse toResponse() {
        return new OwnerItemResponse(
                id,
                name,
                url,
                imageId == null ? null : ImageService.publicUrl(imageId),
                description,
                price,
                currency,
                priority,
                note,
                status,
                statusChangedAt,
                createdAt,
                updatedAt);
    }
}
