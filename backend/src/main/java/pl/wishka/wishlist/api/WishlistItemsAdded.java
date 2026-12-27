package pl.wishka.wishlist.api;

import java.util.List;

/** The owner put items on a list. Published in the transaction that adds them. */
public record WishlistItemsAdded(long wishlistId, List<Long> itemIds) {

    public WishlistItemsAdded {
        itemIds = List.copyOf(itemIds);
    }
}
