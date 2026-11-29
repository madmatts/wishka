package pl.wishka.item.domain;

import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;

/** The fields an owner fills in or edits; already validated and trimmed. */
public record ItemDetails(
        String name,
        @Nullable String url,
        @Nullable UUID imageId,
        @Nullable String description,
        @Nullable BigDecimal price,
        String currency,
        ItemPriority priority,
        @Nullable String note) {}
