package pl.wishka.wishlist.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import pl.wishka.wishlist.api.Occasion;
import pl.wishka.wishlist.domain.WishlistDetails;

/** Create or edit a list. Occasion, its label and the date are all optional (D-13). */
public record WishlistRequest(
        @NotBlank @Size(max = 100) String name,
        @Nullable Occasion occasion,
        @Nullable @Size(max = 60) String occasionLabel,
        @Nullable LocalDate occasionDate) {

    WishlistDetails toDetails() {
        return new WishlistDetails(name.strip(), occasion, blankToNull(occasionLabel), occasionDate);
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
