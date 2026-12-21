package pl.wishka.reservation.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.item.api.ItemLookup;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.reservation.api.NewReservation;
import pl.wishka.reservation.api.ReservationState;
import pl.wishka.reservation.domain.CancelReason;
import pl.wishka.reservation.domain.Reservation;
import pl.wishka.reservation.domain.ReservationRepository;
import pl.wishka.reservation.domain.ReservationStatus;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;

/** What givers do with reservations, one transaction each. Rate limits come first, in {@link ReservationFacade}. */
@Service
class ReservationService {

    private static final String ONE_PER_ITEM = "uq_reservations_active";

    private final ReservationRepository reservations;
    private final ItemLookup items;
    private final Wishlists wishlists;
    private final UserAccounts users;
    private final ReservationNotifier notifier;
    private final Clock clock;

    ReservationService(
            ReservationRepository reservations,
            ItemLookup items,
            Wishlists wishlists,
            UserAccounts users,
            ReservationNotifier notifier,
            Clock clock) {
        this.reservations = reservations;
        this.items = items;
        this.wishlists = wishlists;
        this.users = users;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Map<Long, ReservationState> among(Collection<Long> itemIds, OptionalLong viewerId) {
        if (itemIds.isEmpty()) {
            return Map.of();
        }
        return reservations.findActive(itemIds).stream()
                .collect(Collectors.toMap(Reservation::getItemId, reservation -> state(reservation, viewerId)));
    }

    private static ReservationState state(Reservation reservation, OptionalLong viewerId) {
        Long reserver = reservation.getUserId();
        boolean yours = reserver != null && viewerId.isPresent() && viewerId.getAsLong() == reserver;
        boolean waiting = reservation.getStatus() == ReservationStatus.CONFIRMED;
        return new ReservationState(yours, yours && waiting ? reservation.getDueAt() : null);
    }

    @Transactional
    public NewReservation reserve(long userId, long wishlistId, long itemId, @Nullable LocalDate dueDate) {
        verifiedUser(userId);
        ItemSnapshot item = items.lockActive(itemId)
                .filter(found -> found.ownerId() != userId)
                .orElseThrow(() -> new ApiException(ErrorCode.ITEM_NOT_FOUND));
        if (reservations.findActive(itemId).isPresent()) {
            throw new ApiException(ErrorCode.RESERVATION_TAKEN);
        }
        Instant now = clock.instant();
        LocalDate occasion = occasionDate(wishlistId);
        LocalDate due = dueDate == null ? ReservationDates.defaultDue(occasion, now) : dueDate;
        ReservationDates.check(due, occasion, now);
        Reservation reservation = new Reservation(item, userId, wishlistId, now);
        reservation.setDue(ReservationDates.endOf(due), ReservationDates.reminder(due, now));
        try {
            reservations.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException e) {
            // Two people at the same moment: the unique index decides.
            if (String.valueOf(e.getMessage()).contains(ONE_PER_ITEM)) {
                throw new ApiException(ErrorCode.RESERVATION_TAKEN);
            }
            throw e;
        }
        notifier.confirmed(reservation, item);
        return new NewReservation(reservation.getId(), reservation.getDueAt());
    }

    /** Also takes back "bought", as long as the item is still on the owner's wish list. */
    @Transactional
    public void cancel(long userId, long reservationId) {
        Reservation reservation = own(userId, reservationId);
        ItemSnapshot item = item(reservation);
        if (!isCancellable(reservation, item)) {
            throw new ApiException(ErrorCode.RESERVATION_NOT_FOUND);
        }
        reservation.cancel(CancelReason.BY_RESERVER, clock.instant());
        notifier.cancelled(reservation, item);
    }

    static boolean isCancellable(Reservation reservation, ItemSnapshot item) {
        return reservation.getStatus() == ReservationStatus.CONFIRMED
                || (reservation.getStatus() == ReservationStatus.FULFILLED && item.status() == ItemStatus.ACTIVE);
    }

    @Transactional
    public void markBought(long userId, long reservationId) {
        waiting(userId, reservationId).fulfil(clock.instant());
    }

    @Transactional
    public void changeDueDate(long userId, long reservationId, LocalDate dueDate) {
        Reservation reservation = waiting(userId, reservationId);
        Instant now = clock.instant();
        ReservationDates.check(dueDate, occasionDate(reservation.getWishlistId()), now);
        reservation.setDue(ReservationDates.endOf(dueDate), ReservationDates.reminder(dueDate, now));
    }

    @Transactional
    public void askReserver(long userId, long itemId, @Nullable String message) {
        UserAccount asker = verifiedUser(userId);
        Reservation reservation = reservations
                .findActive(itemId)
                .filter(found -> found.getUserId() != null && found.getUserId() != userId)
                .orElseThrow(() -> new ApiException(ErrorCode.ITEM_NOT_RESERVED));
        notifier.asked(reservation, item(reservation), asker, message);
    }

    private Reservation own(long userId, long reservationId) {
        return reservations
                .findOwnActiveForUpdate(reservationId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESERVATION_NOT_FOUND));
    }

    private Reservation waiting(long userId, long reservationId) {
        Reservation reservation = own(userId, reservationId);
        if (reservation.getStatus() != ReservationStatus.CONFIRMED) {
            throw new ApiException(ErrorCode.RESERVATION_NOT_FOUND);
        }
        return reservation;
    }

    private ItemSnapshot item(Reservation reservation) {
        return items.findAllById(List.of(reservation.getItemId())).getFirst();
    }

    private @Nullable LocalDate occasionDate(@Nullable Long wishlistId) {
        return wishlistId == null
                ? null
                : wishlists.findById(wishlistId).map(WishlistInfo::occasionDate).orElse(null);
    }

    /** Reserving and asking need a confirmed email (D-6, D-45). */
    private UserAccount verifiedUser(long userId) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (!user.emailVerified()) {
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        return user;
    }
}
