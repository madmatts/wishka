package pl.wishka.sharing.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListShareRepository extends JpaRepository<ListShare, Long> {

    List<ListShare> findByWishlistId(long wishlistId);

    List<ListShare> findByWishlistIdIn(Collection<Long> wishlistIds);

    List<ListShare> findByCircleIdIn(Collection<Long> circleIds);

    boolean existsByWishlistIdAndCircleIdIn(long wishlistId, Collection<Long> circleIds);
}
