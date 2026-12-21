package pl.wishka.reservation.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.item.api.ItemLookup;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.reservation.application.MyReservations.Changes;
import pl.wishka.reservation.application.MyReservations.Entry;
import pl.wishka.reservation.application.MyReservations.Group;
import pl.wishka.reservation.application.MyReservations.OwnerAction;
import pl.wishka.reservation.domain.CancelReason;
import pl.wishka.reservation.domain.Reservation;
import pl.wishka.reservation.domain.ReservationRepository;
import pl.wishka.reservation.domain.ReservationStatus;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;

/** Builds "My reservations", grouped by person and list; the most urgent (or latest ended) first. */
@Service
@Transactional(readOnly = true)
public class MyReservationsService {

    private static final Limit ENDED_SHOWN = Limit.of(50);

    private final ReservationRepository reservations;
    private final ItemLookup items;
    private final Wishlists wishlists;
    private final UserAccounts users;

    MyReservationsService(
            ReservationRepository reservations, ItemLookup items, Wishlists wishlists, UserAccounts users) {
        this.reservations = reservations;
        this.items = items;
        this.wishlists = wishlists;
        this.users = users;
    }

    public MyReservations list(long userId) {
        List<Reservation> active =
                reservations.findByUserIdAndStatusOrderByDueAtAscIdAsc(userId, ReservationStatus.CONFIRMED);
        List<Reservation> ended = reservations.findByUserIdAndStatusNotOrderByEndedAtDescIdDesc(
                userId, ReservationStatus.CONFIRMED, ENDED_SHOWN);
        List<Reservation> all = Stream.concat(active.stream(), ended.stream()).toList();
        Map<Long, ItemSnapshot> itemsById =
                byId(items.findAllById(all.stream().map(Reservation::getItemId).toList()), ItemSnapshot::id);
        Map<Long, WishlistInfo> listsById = byId(
                wishlists.findAllById(all.stream()
                        .map(Reservation::getWishlistId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet())),
                WishlistInfo::id);
        Map<Long, UserAccount> ownersById = byId(
                users.findAllById(
                        itemsById.values().stream().map(ItemSnapshot::ownerId).collect(Collectors.toSet())),
                UserAccount::id);
        return new MyReservations(
                active.size(),
                groups(active, itemsById, listsById, ownersById),
                ended.size(),
                groups(ended, itemsById, listsById, ownersById));
    }

    private record GroupKey(long ownerId, @Nullable Long wishlistId) {}

    private static List<Group> groups(
            List<Reservation> reservations,
            Map<Long, ItemSnapshot> items,
            Map<Long, WishlistInfo> lists,
            Map<Long, UserAccount> owners) {
        Map<GroupKey, List<Entry>> entries = new LinkedHashMap<>();
        for (Reservation reservation : reservations) {
            ItemSnapshot item = items.get(reservation.getItemId());
            GroupKey key = new GroupKey(item.ownerId(), reservation.getWishlistId());
            entries.computeIfAbsent(key, k -> new ArrayList<>()).add(entry(reservation, item));
        }
        return entries.entrySet().stream()
                .map(group -> group(group.getKey(), group.getValue(), lists, owners))
                .toList();
    }

    private static Group group(
            GroupKey key, List<Entry> entries, Map<Long, WishlistInfo> lists, Map<Long, UserAccount> owners) {
        String ownerName = owners.get(key.ownerId()).displayName();
        WishlistInfo list = key.wishlistId() == null ? null : lists.get(key.wishlistId());
        return list == null
                ? new Group(ownerName, null, null, null, null, entries)
                : new Group(
                        ownerName, list.name(), list.occasion(), list.occasionLabel(), list.occasionDate(), entries);
    }

    private static Entry entry(Reservation reservation, ItemSnapshot item) {
        boolean waiting = reservation.getStatus() == ReservationStatus.CONFIRMED;
        return new Entry(
                reservation.getId(),
                waiting ? item.name() : reservation.getItemName(),
                waiting ? item.url() : null,
                waiting ? item.imageUrl() : null,
                waiting ? item.price() : reservation.getItemPrice(),
                waiting ? item.currency() : reservation.getItemCurrency(),
                reservation.getStatus(),
                ReservationDates.day(reservation.getDueAt()),
                ReservationService.isCancellable(reservation, item),
                ownerAction(reservation, item),
                waiting ? changes(reservation, item) : null);
    }

    private static @Nullable OwnerAction ownerAction(Reservation reservation, ItemSnapshot item) {
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            CancelReason reason = reservation.getCancelReason();
            return reason == CancelReason.OWNER_BOUGHT
                    ? OwnerAction.BOUGHT
                    : reason == CancelReason.OWNER_DELETED ? OwnerAction.DELETED : null;
        }
        if (reservation.getStatus() == ReservationStatus.FULFILLED && !reservation.isFulfilledByOwner()) {
            return item.status() == ItemStatus.BOUGHT_BY_OWNER
                    ? OwnerAction.BOUGHT
                    : item.status() == ItemStatus.DELETED ? OwnerAction.DELETED : null;
        }
        return null;
    }

    private static @Nullable Changes changes(Reservation reservation, ItemSnapshot item) {
        boolean nameChanged = !reservation.getItemName().equals(item.name());
        boolean priceChanged = reservation.getItemPrice() == null || item.price() == null
                ? reservation.getItemPrice() != item.price()
                : reservation.getItemPrice().compareTo(item.price()) != 0
                        || !reservation.getItemCurrency().equals(item.currency());
        boolean linkChanged = !Objects.equals(reservation.getItemUrl(), item.url());
        boolean descriptionChanged = !Objects.equals(reservation.getItemDescription(), item.description());
        if (!nameChanged && !priceChanged && !linkChanged && !descriptionChanged) {
            return null;
        }
        return new Changes(
                nameChanged ? reservation.getItemName() : null,
                priceChanged,
                priceChanged ? reservation.getItemPrice() : null,
                reservation.getItemCurrency(),
                linkChanged,
                descriptionChanged);
    }

    private static <T> Map<Long, T> byId(List<T> values, Function<T, Long> id) {
        return values.stream().collect(Collectors.toMap(id, Function.identity()));
    }
}
