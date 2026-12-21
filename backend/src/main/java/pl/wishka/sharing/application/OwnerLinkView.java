package pl.wishka.sharing.application;

import pl.wishka.wishlist.api.OwnerWishlistDetail;

/** The owner opened their own public link: the same list they get from {@code /api/me/wishlists/{id}}. */
public record OwnerLinkView(OwnerWishlistDetail list) implements LinkView {

    @Override
    public boolean viewerIsOwner() {
        return true;
    }
}
