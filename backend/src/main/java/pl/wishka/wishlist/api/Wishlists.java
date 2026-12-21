package pl.wishka.wishlist.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** The wishlist module's API for other modules. It does no access checks: the caller decides who may see a list. */
public interface Wishlists {

    Optional<WishlistInfo> findById(long wishlistId);

    /** The lists that exist among {@code wishlistIds}, newest first. */
    List<WishlistInfo> findAllById(Collection<Long> wishlistIds);

    /** The list behind a public link; empty when the link was revoked or replaced. */
    Optional<WishlistInfo> findByShareToken(String shareToken);

    /** Exactly what {@code GET /api/me/wishlists/{id}} returns. Throws {@code WISHLIST_NOT_FOUND}. */
    OwnerWishlistDetail ownerView(long ownerId, long wishlistId);
}
