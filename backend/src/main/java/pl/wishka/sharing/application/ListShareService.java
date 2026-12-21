package pl.wishka.sharing.application;

import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.api.Circles;
import pl.wishka.circle.api.OwnedCircle;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.sharing.application.OwnerListShares.OwnerCircleShare;
import pl.wishka.sharing.domain.ListShare;
import pl.wishka.sharing.domain.ListShareRepository;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.Wishlists;

/** The owner's side: which of their circles see a list. Someone else's list or circle is "not found". */
@Service
public class ListShareService {

    private final ListShareRepository shares;
    private final Wishlists wishlists;
    private final Circles circles;
    private final UserAccounts users;
    private final Clock clock;

    public ListShareService(
            ListShareRepository shares, Wishlists wishlists, Circles circles, UserAccounts users, Clock clock) {
        this.shares = shares;
        this.wishlists = wishlists;
        this.circles = circles;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public OwnerListShares get(long ownerId, long wishlistId) {
        requireOwned(ownerId, wishlistId);
        return view(circles.ownedBy(ownerId), sharedCircleIds(shares.findByWishlistId(wishlistId)));
    }

    /**
     * Makes {@code circleIds} the exact set of circles that see the list. Removing a circle ends its members' access at
     * once. Sharing needs a confirmed email address (D-6); taking shares away doesn't.
     */
    @Transactional
    public OwnerListShares set(long ownerId, long wishlistId, Collection<Long> circleIds) {
        requireOwned(ownerId, wishlistId);
        List<OwnedCircle> owned = circles.ownedBy(ownerId);
        Set<Long> wanted = new HashSet<>(circleIds);
        if (!owned.stream().map(OwnedCircle::id).collect(Collectors.toSet()).containsAll(wanted)) {
            throw new ApiException(ErrorCode.CIRCLE_NOT_FOUND);
        }
        if (!wanted.isEmpty()
                && !users.findById(ownerId).map(UserAccount::emailVerified).orElse(false)) {
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        List<ListShare> current = shares.findByWishlistId(wishlistId);
        Set<Long> already = sharedCircleIds(current);
        shares.deleteAll(current.stream()
                .filter(share -> !wanted.contains(share.getCircleId()))
                .toList());
        shares.saveAll(wanted.stream()
                .filter(circleId -> !already.contains(circleId))
                .map(circleId -> new ListShare(wishlistId, circleId, clock.instant()))
                .toList());
        return view(owned, wanted);
    }

    private void requireOwned(long ownerId, long wishlistId) {
        wishlists
                .findById(wishlistId)
                .filter(list -> list.ownerId() == ownerId)
                .orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
    }

    private static Set<Long> sharedCircleIds(List<ListShare> shares) {
        return shares.stream().map(ListShare::getCircleId).collect(Collectors.toSet());
    }

    private static OwnerListShares view(List<OwnedCircle> owned, Set<Long> shared) {
        return new OwnerListShares(owned.stream()
                .map(circle -> new OwnerCircleShare(
                        circle.id(), circle.name(), circle.memberCount(), shared.contains(circle.id())))
                .toList());
    }
}
