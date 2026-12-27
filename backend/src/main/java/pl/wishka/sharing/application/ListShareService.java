package pl.wishka.sharing.application;

import java.time.Clock;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.api.Circles;
import pl.wishka.circle.api.OwnedCircle;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.sharing.application.OwnerListShares.OwnerCircleShare;
import pl.wishka.sharing.domain.ListShare;
import pl.wishka.sharing.domain.ListShareRepository;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;

/** The owner's side: which of their circles see a list. Someone else's list or circle is "not found". */
@Service
public class ListShareService {

    private final ListShareRepository shares;
    private final Wishlists wishlists;
    private final Circles circles;
    private final UserAccounts users;
    private final ListAdditionsService additions;
    private final NotificationPublisher notifications;
    private final SharedListLinks links;
    private final Clock clock;

    public ListShareService(
            ListShareRepository shares,
            Wishlists wishlists,
            Circles circles,
            UserAccounts users,
            ListAdditionsService additions,
            NotificationPublisher notifications,
            SharedListLinks links,
            Clock clock) {
        this.shares = shares;
        this.wishlists = wishlists;
        this.circles = circles;
        this.users = users;
        this.additions = additions;
        this.notifications = notifications;
        this.links = links;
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
        WishlistInfo list = requireOwned(ownerId, wishlistId);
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
        tellNewViewers(list, already, wanted);
        return view(owned, wanted);
    }

    /**
     * Members who couldn't see the list until now are told once (D-48). Taking the share away and giving it back soon
     * doesn't tell them again: the key stays in the outbox for as long as delivered events are kept.
     */
    private void tellNewViewers(WishlistInfo list, Set<Long> before, Set<Long> now) {
        if (before.isEmpty() && !now.isEmpty()) {
            additions.forget(list.id());
        }
        Set<Long> alreadySaw = circles.membersOf(before);
        String ownerName =
                users.findById(list.ownerId()).map(UserAccount::displayName).orElse("");
        circles.membersOf(now).stream()
                .filter(memberId -> !alreadySaw.contains(memberId) && memberId != list.ownerId())
                .forEach(memberId -> notifications.publish(new NotificationEvent(
                                NotificationType.LIST_SHARED,
                                Recipient.user(memberId),
                                Map.of(
                                        "ownerName", ownerName,
                                        "listName", list.name(),
                                        "actionUrl", links.list(list.id())),
                                "list-shared:" + list.id() + ":" + memberId)
                        .mentioning(list.ownerId())));
    }

    private WishlistInfo requireOwned(long ownerId, long wishlistId) {
        return wishlists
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
