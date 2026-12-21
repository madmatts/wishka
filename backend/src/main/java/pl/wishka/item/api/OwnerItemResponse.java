package pl.wishka.item.api;

import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Owner view of an item ({@code /api/me/**}), also embedded in the owner's list views. Never carries reservation data,
 * not even a flag (golden rule 1): the giver view is a separate type ({@link GiftItem}). The spoiler tests check every field name.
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
        Instant updatedAt) {}
