package pl.wishka.sharing.application;

import java.util.Map;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.item.api.GiftItem;
import pl.wishka.item.api.GiftItems;
import pl.wishka.reservation.api.ReservationState;
import pl.wishka.reservation.api.Reservations;
import pl.wishka.sharing.application.PublicListView.PublicItemView;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;

/** The public link: the token is the access control. A revoked, replaced or unknown token is "not found". */
@Service
@Transactional(readOnly = true)
public class PublicLinkService {

    private final Wishlists wishlists;
    private final GiftItems items;
    private final UserAccounts users;
    private final Reservations reservations;

    public PublicLinkService(Wishlists wishlists, GiftItems items, UserAccounts users, Reservations reservations) {
        this.wishlists = wishlists;
        this.items = items;
        this.users = users;
        this.reservations = reservations;
    }

    /** @param viewerId the logged-in user, if any: the owner gets the owner view, never the public one */
    public LinkView view(String shareToken, OptionalLong viewerId) {
        WishlistInfo list = find(shareToken);
        if (viewerId.isPresent() && viewerId.getAsLong() == list.ownerId()) {
            return new OwnerLinkView(wishlists.ownerView(list.ownerId(), list.id()));
        }
        UserAccount owner =
                users.findById(list.ownerId()).orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
        Map<Long, ReservationState> reserved = reservations.among(list.itemIds(), viewerId);
        return new PublicListView(
                list.name(),
                owner.displayName(),
                list.occasion(),
                list.occasionLabel(),
                list.occasionDate(),
                items.findActive(list.itemIds()).stream()
                        .map(item -> itemView(item, reserved.get(item.id())))
                        .toList());
    }

    /** The list, for someone who isn't its owner; otherwise {@code WISHLIST_NOT_FOUND} (D-35). */
    WishlistInfo visibleList(long userId, String shareToken) {
        WishlistInfo list = find(shareToken);
        if (list.ownerId() == userId) {
            throw new ApiException(ErrorCode.WISHLIST_NOT_FOUND);
        }
        return list;
    }

    private WishlistInfo find(String shareToken) {
        return wishlists.findByShareToken(shareToken).orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
    }

    private static PublicItemView itemView(GiftItem item, @Nullable ReservationState reservation) {
        return new PublicItemView(
                item.id(),
                item.name(),
                item.url(),
                item.imageUrl(),
                item.description(),
                item.price(),
                item.currency(),
                item.priority(),
                reservation != null,
                reservation != null && reservation.yours());
    }
}
