package pl.wishka.wishlist.application;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import pl.wishka.wishlist.api.Occasion;

/**
 * A list on the owner's overview ({@code /api/me/**}). No reservation data of any kind (golden rule 1).
 *
 * @param itemCount active items on the list (archived ones are hidden, D-8)
 * @param shareLink the public link, {@code null} when there is none
 */
public record OwnerWishlistSummary(
        long id,
        String name,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate,
        int itemCount,
        @Nullable ShareLink shareLink,
        Instant createdAt,
        Instant updatedAt) {}
