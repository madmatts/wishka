package pl.wishka.sharing.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.api.Circles;
import pl.wishka.circle.api.OwnedCircle;
import pl.wishka.sharing.domain.ListShare;
import pl.wishka.sharing.domain.ListShareRepository;
import pl.wishka.wishlist.api.SharedCircle;
import pl.wishka.wishlist.api.WishlistAudience;

/** Tells the wishlist module which circles see the owner's lists. */
@Service
class WishlistAudienceService implements WishlistAudience {

    private final ListShareRepository shares;
    private final Circles circles;

    WishlistAudienceService(ListShareRepository shares, Circles circles) {
        this.shares = shares;
        this.circles = circles;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<SharedCircle>> circlesByWishlist(long ownerId, Collection<Long> wishlistIds) {
        Map<Long, Set<Long>> circleIds = shares.findByWishlistIdIn(wishlistIds).stream()
                .collect(Collectors.groupingBy(
                        ListShare::getWishlistId, Collectors.mapping(ListShare::getCircleId, Collectors.toSet())));
        if (circleIds.isEmpty()) {
            return Map.of();
        }
        List<OwnedCircle> owned = circles.ownedBy(ownerId);
        return circleIds.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> owned.stream()
                                .filter(circle -> entry.getValue().contains(circle.id()))
                                .map(circle -> new SharedCircle(circle.id(), circle.name()))
                                .toList()));
    }
}
