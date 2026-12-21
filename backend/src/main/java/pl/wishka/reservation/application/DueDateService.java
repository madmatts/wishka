package pl.wishka.reservation.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.item.api.ItemLookup;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.reservation.domain.Reservation;
import pl.wishka.reservation.domain.ReservationRepository;

/** Due dates (D-37): remind the reserver the day before, release the item when the date passes without any action. */
@Service
public class DueDateService {

    private final ReservationRepository reservations;
    private final ItemLookup items;
    private final ReservationNotifier notifier;
    private final Clock clock;

    DueDateService(ReservationRepository reservations, ItemLookup items, ReservationNotifier notifier, Clock clock) {
        this.reservations = reservations;
        this.items = items;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Releases one batch; returns its size. */
    @Transactional
    public int expireOverdue() {
        Instant now = clock.instant();
        return forEach(reservations.lockOverdue(now), (reservation, item) -> {
            reservation.expire(now);
            notifier.expired(reservation, item);
        });
    }

    /** Reminds one batch; returns its size. */
    @Transactional
    public int remindDueSoon() {
        return forEach(reservations.lockToRemind(clock.instant()), (reservation, item) -> {
            reservation.reminded();
            notifier.dueSoon(reservation, item);
        });
    }

    private int forEach(List<Reservation> batch, BiConsumer<Reservation, ItemSnapshot> action) {
        for (Reservation reservation : batch) {
            action.accept(
                    reservation,
                    items.findAllById(List.of(reservation.getItemId())).getFirst());
        }
        return batch.size();
    }
}
