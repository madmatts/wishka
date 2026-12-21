package pl.wishka.sharing.application;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.reservation.api.NewReservation;
import pl.wishka.reservation.api.Reservations;
import pl.wishka.wishlist.api.WishlistInfo;

/**
 * Reserving and "ask the reserver" from a list the giver can see: through a circle or through the public link. To
 * everyone else, the list's owner included, the list or item is simply not found.
 */
@Service
public class GiftReservationService {

    private final GiverListService circleLists;
    private final PublicLinkService publicLinks;
    private final Reservations reservations;

    public GiftReservationService(
            GiverListService circleLists, PublicLinkService publicLinks, Reservations reservations) {
        this.circleLists = circleLists;
        this.publicLinks = publicLinks;
        this.reservations = reservations;
    }

    public NewReservation reserve(long userId, long wishlistId, long itemId, @Nullable LocalDate dueDate) {
        return reserve(userId, circleLists.visibleList(userId, wishlistId), itemId, dueDate);
    }

    public NewReservation reserveByLink(long userId, String token, long itemId, @Nullable LocalDate dueDate) {
        return reserve(userId, publicLinks.visibleList(userId, token), itemId, dueDate);
    }

    public void askReserver(long userId, long wishlistId, long itemId, @Nullable String message) {
        ask(userId, circleLists.visibleList(userId, wishlistId), itemId, message);
    }

    public void askReserverByLink(long userId, String token, long itemId, @Nullable String message) {
        ask(userId, publicLinks.visibleList(userId, token), itemId, message);
    }

    private NewReservation reserve(long userId, WishlistInfo list, long itemId, @Nullable LocalDate dueDate) {
        requireOnList(list, itemId);
        return reservations.reserve(userId, list.id(), itemId, dueDate);
    }

    private void ask(long userId, WishlistInfo list, long itemId, @Nullable String message) {
        requireOnList(list, itemId);
        reservations.askReserver(userId, itemId, message);
    }

    private static void requireOnList(WishlistInfo list, long itemId) {
        if (!list.itemIds().contains(itemId)) {
            throw new ApiException(ErrorCode.ITEM_NOT_FOUND);
        }
    }
}
