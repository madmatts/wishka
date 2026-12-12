package pl.wishka.item.web;

import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.application.ImageService;
import pl.wishka.item.application.OwnerItem;

/**
 * Owner view of an item ({@code /api/me/**}). Never carries reservation data, not even a flag (golden rule 1): the
 * giver view is a separate type (Phase 5). {@code OwnerItemSpoilerIT} checks every field name.
 */
public record OwnerItemResponse(
        long id,
        String name,
        @Nullable String url,
        @Nullable String imageUrl,
        @Nullable String description,
        @Nullable BigDecimal price,
        String currency,
        ItemPriority priority,
        @Nullable String note,
        ItemStatus status,
        Instant statusChangedAt,
        Instant createdAt,
        Instant updatedAt) {

    static OwnerItemResponse from(OwnerItem item) {
        return new OwnerItemResponse(
                item.id(),
                item.name(),
                item.url(),
                item.imageId() == null ? null : ImageService.publicUrl(item.imageId()),
                item.description(),
                item.price(),
                item.currency(),
                item.priority(),
                item.note(),
                item.status(),
                item.statusChangedAt(),
                item.createdAt(),
                item.updatedAt());
    }
}
