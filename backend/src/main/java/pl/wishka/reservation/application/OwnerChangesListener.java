package pl.wishka.reservation.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.item.api.ItemChanged;
import pl.wishka.item.api.ItemLookup;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.api.ItemStatusChanged;
import pl.wishka.item.api.OwnerItems;
import pl.wishka.reservation.domain.CancelReason;
import pl.wishka.reservation.domain.Reservation;
import pl.wishka.reservation.domain.ReservationRepository;
import pl.wishka.reservation.domain.ReservationStatus;
import pl.wishka.user.api.AccountDeleting;

/**
 * The owner changed a reserved item: the reserver is told, the owner learns nothing (golden rule 1, D-20). Runs in the
 * owner's transaction, so the change and the notification commit together.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class OwnerChangesListener {

    private final ReservationRepository reservations;
    private final ItemLookup items;
    private final OwnerItems ownerItems;
    private final ReservationNotifier notifier;
    private final Clock clock;

    OwnerChangesListener(
            ReservationRepository reservations,
            ItemLookup items,
            OwnerItems ownerItems,
            ReservationNotifier notifier,
            Clock clock) {
        this.reservations = reservations;
        this.items = items;
        this.ownerItems = ownerItems;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Once the gift is bought, edits no longer matter to the reserver. */
    @EventListener
    public void on(ItemChanged event) {
        if (event.significant()) {
            reservations
                    .findActiveForUpdate(event.after().id())
                    .filter(reservation -> reservation.getStatus() == ReservationStatus.CONFIRMED)
                    .ifPresent(reservation -> notifier.ownerChanged(reservation, event));
        }
    }

    @EventListener
    public void on(ItemStatusChanged event) {
        if (event.from() == ItemStatus.ACTIVE || event.to() == ItemStatus.ACTIVE) {
            reservations
                    .findActiveForUpdate(event.itemId())
                    .ifPresent(reservation -> apply(reservation, event.itemId(), event.to()));
        }
    }

    /**
     * The owner deletes their account: their items and the reservations on them are about to go (D-25). Whoever waits to
     * buy a gift, or already has it, is told. A gift the owner has received needs no word: those items aren't active.
     */
    @EventListener
    public void on(AccountDeleting event) {
        Set<Long> itemIds = ownerItems.activeItemIds(event.userId());
        if (!itemIds.isEmpty()) {
            reservations.findActiveForUpdate(itemIds).forEach(notifier::ownerGone);
        }
    }

    private void apply(Reservation reservation, long itemId, ItemStatus status) {
        Instant now = clock.instant();
        boolean waiting = reservation.getStatus() == ReservationStatus.CONFIRMED;
        switch (status) {
            case ACTIVE -> {
                if (reservation.isFulfilledByOwner()) {
                    reservation.reopen();
                }
            }
            case RECEIVED_AS_GIFT -> {
                if (waiting) {
                    reservation.fulfilByOwner(now);
                }
            }
            case BOUGHT_BY_OWNER -> {
                if (waiting) {
                    reservation.cancel(CancelReason.OWNER_BOUGHT, now);
                }
                notifier.ownerBought(reservation, item(itemId));
            }
            case DELETED -> {
                if (waiting) {
                    reservation.cancel(CancelReason.OWNER_DELETED, now);
                }
                notifier.ownerDeleted(reservation, item(itemId));
            }
        }
    }

    private ItemSnapshot item(long itemId) {
        return items.findAllById(List.of(itemId)).getFirst();
    }
}
