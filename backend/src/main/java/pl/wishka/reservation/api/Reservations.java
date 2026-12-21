package pl.wishka.reservation.api;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;

/**
 * The reservation module's API for giver and public views. Owner-facing code must never use it (golden rule 1, enforced
 * by ArchUnit). The caller has already checked that the user may see the item on that list.
 */
public interface Reservations {

    /**
     * Which of {@code itemIds} are reserved or already bought by a giver; free items are left out.
     *
     * @param viewerId the logged-in viewer, if any, to tell their own reservations apart
     */
    Map<Long, ReservationState> among(Collection<Long> itemIds, OptionalLong viewerId);

    /**
     * Reserves an active item (golden rule 3: once, on every list).
     *
     * @param dueDate until when they'll buy it; {@code null} = the list's occasion date, otherwise 7 days (D-37)
     */
    NewReservation reserve(long userId, long wishlistId, long itemId, @Nullable LocalDate dueDate);

    /** "Ask the reserver": emails the reserver, who decides whether to reply (D-7). */
    void askReserver(long userId, long itemId, @Nullable String message);
}
