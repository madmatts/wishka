package pl.wishka.wishlist.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Who sees a list. Declared here and implemented by the sharing module, so the owner's views can say "shared with:
 * Family" without the wishlist module depending on sharing.
 */
public interface WishlistAudience {

    /** Circles each of the owner's lists is shared with, by list id. Lists shared with nobody are left out. */
    Map<Long, List<SharedCircle>> circlesByWishlist(long ownerId, Collection<Long> wishlistIds);
}
