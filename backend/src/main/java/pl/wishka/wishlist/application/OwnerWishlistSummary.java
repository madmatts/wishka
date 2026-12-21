package pl.wishka.wishlist.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.wishlist.api.Occasion;
import pl.wishka.wishlist.api.ShareLink;
import pl.wishka.wishlist.api.SharedCircle;

/**
 * A list on the owner's overview ({@code /api/me/**}). No reservation data of any kind (golden rule 1).
 *
 * @param itemCount active items on the list (archived ones are hidden, D-8)
 * @param shareLink the public link, {@code null} when there is none
 * @param sharedWith the owner's circles that see the list
 */
public record OwnerWishlistSummary(
        long id,
        String name,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate,
        int itemCount,
        @Nullable ShareLink shareLink,
        List<SharedCircle> sharedWith,
        Instant createdAt,
        Instant updatedAt) {}
