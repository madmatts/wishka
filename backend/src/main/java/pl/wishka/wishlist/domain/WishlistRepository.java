package pl.wishka.wishlist.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WishlistRepository extends JpaRepository<Wishlist, Long> {

    /** Owner check built into the lookup: another user's list is simply "not found" (404, never 403). */
    Optional<Wishlist> findByIdAndOwnerId(long id, long ownerId);

    List<Wishlist> findByOwnerIdOrderByCreatedAtDescIdDesc(long ownerId);

    long countByOwnerId(long ownerId);

    Optional<Wishlist> findByShareToken(String shareToken);

    List<Wishlist> findByIdInOrderByCreatedAtDescIdDesc(Collection<Long> ids);
}
