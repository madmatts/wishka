package pl.wishka.wishlist.domain;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import pl.wishka.wishlist.api.Occasion;

/** The fields an owner fills in or edits; already validated and trimmed. */
public record WishlistDetails(
        String name,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate) {}
