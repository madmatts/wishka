package pl.wishka.item.api;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * An active item as other people may see it, the source of giver and public views. The owner's private note is
 * deliberately not here.
 */
public record GiftItem(
        long id,
        String name,
        @Nullable String url,
        @Nullable String imageUrl,
        @Nullable String description,
        @Nullable BigDecimal price,
        String currency,
        ItemPriority priority) {}
