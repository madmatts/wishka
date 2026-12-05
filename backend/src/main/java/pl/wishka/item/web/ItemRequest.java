package pl.wishka.item.web;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;
import pl.wishka.item.domain.ItemDetails;

/**
 * Create or edit an item. The link must be http(s): givers click it later, so {@code javascript:} and friends are
 * refused here.
 */
public record ItemRequest(
        @NotBlank @Size(max = 300) String name,

        @Nullable @Size(max = 2048) @Pattern(regexp = "(?i)https?://\\S+")
        String url,

        @Nullable UUID imageId,
        @Nullable @Size(max = 2000) String description,

        @Nullable @DecimalMin("0") @DecimalMax("999999999.99") @Digits(integer = 9, fraction = 2)
        BigDecimal price,

        @Nullable @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull ItemPriority priority,
        @Nullable @Size(max = 1000) String note) {

    ItemDetails toDetails() {
        return new ItemDetails(
                name.strip(),
                blankToNull(url),
                imageId,
                blankToNull(description),
                price,
                currency == null ? "PLN" : currency,
                priority,
                blankToNull(note));
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
