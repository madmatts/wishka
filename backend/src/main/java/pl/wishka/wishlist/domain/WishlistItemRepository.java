package pl.wishka.wishlist.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WishlistItemRepository extends JpaRepository<WishlistItem, Long> {

    List<WishlistItem> findByWishlistIdOrderByPositionAscIdAsc(long wishlistId);

    List<WishlistItem> findByWishlistIdInOrderByPositionAscIdAsc(Collection<Long> wishlistIds);

    List<WishlistItem> findByWishlistIdIn(Collection<Long> wishlistIds);
}
