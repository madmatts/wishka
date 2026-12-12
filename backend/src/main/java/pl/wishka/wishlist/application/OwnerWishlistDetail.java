package pl.wishka.wishlist.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.OwnerItemResponse;
import pl.wishka.wishlist.api.Occasion;

/**
 * One list as its owner sees it ({@code /api/me/**}): the active items in the owner's order. No reservation data of
 * any kind (golden rule 1); the giver view is a separate type (Phase 5).
 */
public record OwnerWishlistDetail(
        long id,
        String name,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate,
        List<OwnerItemResponse> items,
        @Nullable ShareLink shareLink,
        Instant createdAt,
        Instant updatedAt) {}
