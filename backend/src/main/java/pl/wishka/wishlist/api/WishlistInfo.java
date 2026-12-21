package pl.wishka.wishlist.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A list as other modules read it, to build giver and public views.
 *
 * @param itemIds every item on the list in the owner's order, archived ones included (filter them out, D-8)
 */
public record WishlistInfo(
        long id,
        long ownerId,
        String name,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate,
        List<Long> itemIds,
        Instant createdAt) {}
