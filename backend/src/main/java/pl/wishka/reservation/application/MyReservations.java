package pl.wishka.reservation.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.reservation.domain.ReservationStatus;
import pl.wishka.wishlist.api.Occasion;

/** "My reservations": what the logged-in giver reserved on other people's lists. */
public record MyReservations(int activeCount, List<Group> active, int endedCount, List<Group> ended) {

    /**
     * Reservations for one person and list.
     *
     * @param listName {@code null} once the list is deleted
     */
    public record Group(
            String ownerName,
            @Nullable String listName,
            @Nullable Occasion occasion,
            @Nullable String occasionLabel,
            @Nullable LocalDate occasionDate,
            List<Entry> reservations) {}

    /**
     * While active, the item as it is now; afterwards as it was when reserved, so nobody follows an item they no longer
     * have anything to do with.
     *
     * @param ownerAction what the owner did with the item, if that matters to the reserver
     * @param changes what the owner changed since it was reserved; {@code null} if nothing
     */
    public record Entry(
            long id,
            String itemName,
            @Nullable String url,
            @Nullable String imageUrl,
            @Nullable BigDecimal price,
            String currency,
            ReservationStatus status,
            LocalDate dueDate,
            boolean cancellable,
            @Nullable OwnerAction ownerAction,
            @Nullable Changes changes) {}

    public enum OwnerAction {
        BOUGHT,
        DELETED
    }

    /**
     * @param previousName {@code null} if the name is the same
     * @param previousPrice the old price when {@code priceChanged}; {@code null} if there was none
     */
    public record Changes(
            @Nullable String previousName,
            boolean priceChanged,
            @Nullable BigDecimal previousPrice,
            String previousCurrency,
            boolean linkChanged,
            boolean descriptionChanged) {}
}
