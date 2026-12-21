package pl.wishka.sharing.application;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.api.CircleMembership;
import pl.wishka.circle.api.Circles;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.item.api.GiftItem;
import pl.wishka.item.api.GiftItems;
import pl.wishka.reservation.api.ReservationState;
import pl.wishka.reservation.api.Reservations;
import pl.wishka.sharing.application.GiverViews.GiverItemView;
import pl.wishka.sharing.application.GiverViews.GiverListSummary;
import pl.wishka.sharing.application.GiverViews.GiverListView;
import pl.wishka.sharing.application.GiverViews.GiverLists;
import pl.wishka.sharing.application.GiverViews.GiverOwner;
import pl.wishka.sharing.application.GiverViews.GiverReservation;
import pl.wishka.sharing.domain.ListShare;
import pl.wishka.sharing.domain.ListShareRepository;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;

/**
 * "Shared with me". A list is visible to a member of at least one of its owner's circles it is shared with, and never
 * to its owner here (golden rule 1). Everything else is "not found", so nothing tells an unshared list from a missing
 * one. Access is resolved on every request, so removing a share or a member works at once.
 */
@Service
@Transactional(readOnly = true)
public class GiverListService {

    private final ListShareRepository shares;
    private final Wishlists wishlists;
    private final Circles circles;
    private final GiftItems items;
    private final UserAccounts users;
    private final Reservations reservations;

    public GiverListService(
            ListShareRepository shares,
            Wishlists wishlists,
            Circles circles,
            GiftItems items,
            UserAccounts users,
            Reservations reservations) {
        this.shares = shares;
        this.wishlists = wishlists;
        this.circles = circles;
        this.items = items;
        this.users = users;
        this.reservations = reservations;
    }

    /** Lists shared with the user, grouped by person (by name), newest list first. */
    public GiverLists list(long userId) {
        Map<Long, CircleMembership> memberships = circles.membershipsOf(userId).stream()
                .collect(Collectors.toMap(CircleMembership::circleId, Function.identity()));
        if (memberships.isEmpty()) {
            return new GiverLists(List.of());
        }
        Map<Long, Set<Long>> circlesByList = shares.findByCircleIdIn(memberships.keySet()).stream()
                .collect(Collectors.groupingBy(
                        ListShare::getWishlistId, Collectors.mapping(ListShare::getCircleId, Collectors.toSet())));
        Map<Long, List<WishlistInfo>> byOwner = wishlists.findAllById(circlesByList.keySet()).stream()
                .filter(list -> list.ownerId() != userId)
                .collect(Collectors.groupingBy(WishlistInfo::ownerId));
        Set<Long> itemIds = new HashSet<>();
        byOwner.values().forEach(lists -> lists.forEach(list -> itemIds.addAll(list.itemIds())));
        Set<Long> active = items.activeAmong(itemIds);

        List<GiverOwner> owners = new ArrayList<>();
        users.findAllById(byOwner.keySet()).stream()
                .sorted(Comparator.comparing(UserAccount::displayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(UserAccount::id))
                .forEach(owner -> {
                    List<WishlistInfo> lists = byOwner.get(owner.id());
                    List<String> circleNames = lists.stream()
                            .flatMap(list -> circlesByList.get(list.id()).stream())
                            .distinct()
                            .sorted()
                            .map(circleId -> memberships.get(circleId).circleName())
                            .toList();
                    owners.add(new GiverOwner(
                            owner.displayName(),
                            circleNames,
                            lists.stream().map(list -> summary(list, active)).toList()));
                });
        return new GiverLists(owners);
    }

    /** Throws {@code WISHLIST_NOT_FOUND} unless the list is shared with one of the user's circles. */
    public GiverListView get(long userId, long wishlistId) {
        WishlistInfo list = visibleList(userId, wishlistId);
        UserAccount owner =
                users.findById(list.ownerId()).orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
        Map<Long, ReservationState> reserved = reservations.among(list.itemIds(), OptionalLong.of(userId));
        return new GiverListView(
                list.id(),
                list.name(),
                owner.displayName(),
                list.occasion(),
                list.occasionLabel(),
                list.occasionDate(),
                items.findActive(list.itemIds()).stream()
                        .map(item -> itemView(item, reserved.get(item.id())))
                        .toList());
    }

    /** The list, if one of the user's circles sees it; otherwise {@code WISHLIST_NOT_FOUND}. */
    WishlistInfo visibleList(long userId, long wishlistId) {
        return wishlists
                .findById(wishlistId)
                .filter(found -> canView(userId, found))
                .orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
    }

    private boolean canView(long userId, WishlistInfo list) {
        if (list.ownerId() == userId) {
            return false;
        }
        List<Long> ownersCircles = circles.membershipsOf(userId).stream()
                .filter(membership -> membership.ownerId() == list.ownerId())
                .map(CircleMembership::circleId)
                .toList();
        return !ownersCircles.isEmpty() && shares.existsByWishlistIdAndCircleIdIn(list.id(), ownersCircles);
    }

    private static GiverListSummary summary(WishlistInfo list, Set<Long> active) {
        return new GiverListSummary(
                list.id(), list.name(), list.occasion(), list.occasionLabel(), list.occasionDate(), (int)
                        list.itemIds().stream().filter(active::contains).count());
    }

    private static GiverItemView itemView(GiftItem item, @Nullable ReservationState reservation) {
        return new GiverItemView(
                item.id(),
                item.name(),
                item.url(),
                item.imageUrl(),
                item.description(),
                item.price(),
                item.currency(),
                item.priority(),
                GiverReservation.of(reservation));
    }
}
