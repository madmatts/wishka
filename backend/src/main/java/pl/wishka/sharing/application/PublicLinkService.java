package pl.wishka.sharing.application;

import java.util.OptionalLong;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.item.api.GiftItem;
import pl.wishka.item.api.GiftItems;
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

    public PublicLinkService(Wishlists wishlists, GiftItems items, UserAccounts users) {
        this.wishlists = wishlists;
        this.items = items;
        this.users = users;
    }

    /** @param viewerId the logged-in user, if any: the owner gets the owner view, never the public one */
    public LinkView view(String shareToken, OptionalLong viewerId) {
        WishlistInfo list = wishlists
                .findByShareToken(shareToken)
                .orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
        if (viewerId.isPresent() && viewerId.getAsLong() == list.ownerId()) {
            return new OwnerLinkView(wishlists.ownerView(list.ownerId(), list.id()));
        }
        UserAccount owner =
                users.findById(list.ownerId()).orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
        return new PublicListView(
                list.name(),
                owner.displayName(),
                list.occasion(),
                list.occasionLabel(),
                list.occasionDate(),
                items.findActive(list.itemIds()).stream()
                        .map(PublicLinkService::itemView)
                        .toList());
    }

    /** Nothing is reserved until reservations exist (Phase 6). */
    private static PublicItemView itemView(GiftItem item) {
        return new PublicItemView(
                item.id(),
                item.name(),
                item.url(),
                item.imageUrl(),
                item.description(),
                item.price(),
                item.currency(),
                item.priority(),
                false);
    }
}
