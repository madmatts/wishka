package pl.wishka.item.api;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/** An item at one moment, in any status. Without the owner's private note, which never leaves the item module. */
public record ItemSnapshot(
        long id,
        long ownerId,
        String name,
        @Nullable String url,
        @Nullable String imageUrl,
        @Nullable String description,
        @Nullable BigDecimal price,
        String currency,
        ItemStatus status) {}
