package pl.wishka.sharing.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;
import pl.wishka.wishlist.api.Occasion;

/**
 * A list as a link visitor sees it: "reserved" without saying by whom (D-7). {@code reservedByYou} only ever for a
 * logged-in visitor; without an account the list is read-only (D-45).
 */
public record PublicListView(
        String name,
        String ownerName,
        @Nullable Occasion occasion,
        @Nullable String occasionLabel,
        @Nullable LocalDate occasionDate,
        List<PublicItemView> items)
        implements LinkView {

    @Override
    public boolean viewerIsOwner() {
        return false;
    }

    public record PublicItemView(
            long id,
            String name,
            @Nullable String url,
            @Nullable String imageUrl,
            @Nullable String description,
            @Nullable BigDecimal price,
            String currency,
            ItemPriority priority,
            boolean reserved,
            boolean reservedByYou) {}
}
