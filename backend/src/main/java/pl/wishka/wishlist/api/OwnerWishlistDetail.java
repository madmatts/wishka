package pl.wishka.wishlist.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.OwnerItemResponse;

/**
 * One list as its owner sees it ({@code /api/me/**}): the active items in the owner's order. No reservation data of
 * any kind (golden rule 1); the giver view is a separate type.
 *
 * @param sharedWith the owner's circles that see the list
 */
public record OwnerWishlistDetail(
        long id,
        String name,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate,
        List<OwnerItemResponse> items,
        @Nullable ShareLink shareLink,
        List<SharedCircle> sharedWith,
        Instant createdAt,
        Instant updatedAt) {}
