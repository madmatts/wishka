package pl.wishka.sharing.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.item.api.ItemPriority;
import pl.wishka.reservation.api.ReservationState;
import pl.wishka.wishlist.api.Occasion;

/**
 * What a circle member sees of someone else's lists ({@code /api/shared/lists}). Never returned to the lists' owner
 * (golden rule 1). Never says who reserved something, only whether it was the viewer (D-7).
 */
public final class GiverViews {

    private GiverViews() {}

    public record GiverLists(List<GiverOwner> owners) {}

    /**
     * One person who shares lists with me.
     *
     * @param circles names of their circles I'm in that these lists come from
     */
    public record GiverOwner(String displayName, List<String> circles, List<GiverListSummary> lists) {}

    /** @param itemCount active items (D-8) */
    public record GiverListSummary(
            long id,
            String name,
            @Nullable Occasion occasion,
            @Nullable String occasionLabel,
            @Nullable LocalDate occasionDate,
            int itemCount) {}

    public record GiverListView(
            long id,
            String name,
            String ownerName,
            @Nullable Occasion occasion,
            @Nullable String occasionLabel,
            @Nullable LocalDate occasionDate,
            List<GiverItemView> items) {}

    public record GiverItemView(
            long id,
            String name,
            @Nullable String url,
            @Nullable String imageUrl,
            @Nullable String description,
            @Nullable BigDecimal price,
            String currency,
            ItemPriority priority,
            GiverReservation reservation) {}

    /** @param dueAt only for {@code RESERVED_BY_YOU}, until it's bought */
    public record GiverReservation(
            GiverReservationStatus status, @Nullable Instant dueAt) {

        static GiverReservation of(@Nullable ReservationState state) {
            if (state == null) {
                return new GiverReservation(GiverReservationStatus.AVAILABLE, null);
            }
            return state.yours()
                    ? new GiverReservation(GiverReservationStatus.RESERVED_BY_YOU, state.dueAt())
                    : new GiverReservation(GiverReservationStatus.RESERVED, null);
        }
    }

    public enum GiverReservationStatus {
        AVAILABLE,
        RESERVED,
        RESERVED_BY_YOU
    }
}
