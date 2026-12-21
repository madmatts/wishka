package pl.wishka.reservation.application;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.OptionalLong;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.ratelimit.EmailRateLimiter;
import pl.wishka.common.ratelimit.RateLimit;
import pl.wishka.reservation.api.NewReservation;
import pl.wishka.reservation.api.ReservationState;
import pl.wishka.reservation.api.Reservations;

/**
 * Rate limits in front of {@link ReservationService} (D-10). Deliberately not transactional: the limiter uses its own
 * transaction, and taking a second connection while holding one could exhaust the pool when many people reserve at once.
 */
@Service
public class ReservationFacade implements Reservations {

    /** Reserving and cancelling, per user. */
    private static final RateLimit CHANGES = new RateLimit("reservation-changes", 60, Duration.ofHours(1));
    /** "Ask the reserver" sends mail to someone who can't be seen: not too often. */
    private static final RateLimit ASKS_PER_ITEM = new RateLimit("reservation-asks-item", 3, Duration.ofDays(1));

    private static final RateLimit ASKS_PER_USER = new RateLimit("reservation-asks", 20, Duration.ofDays(1));

    private final ReservationService service;
    private final EmailRateLimiter limiter;

    ReservationFacade(ReservationService service, EmailRateLimiter limiter) {
        this.service = service;
        this.limiter = limiter;
    }

    @Override
    public Map<Long, ReservationState> among(Collection<Long> itemIds, OptionalLong viewerId) {
        return service.among(itemIds, viewerId);
    }

    @Override
    public NewReservation reserve(long userId, long wishlistId, long itemId, @Nullable LocalDate dueDate) {
        limit(CHANGES, "user:" + userId);
        return service.reserve(userId, wishlistId, itemId, dueDate);
    }

    @Override
    public void askReserver(long userId, long itemId, @Nullable String message) {
        limit(ASKS_PER_USER, "user:" + userId);
        limit(ASKS_PER_ITEM, "user:" + userId + ":item:" + itemId);
        service.askReserver(userId, itemId, message == null || message.isBlank() ? null : message.strip());
    }

    public void cancel(long userId, long reservationId) {
        limit(CHANGES, "user:" + userId);
        service.cancel(userId, reservationId);
    }

    public void markBought(long userId, long reservationId) {
        service.markBought(userId, reservationId);
    }

    public void changeDueDate(long userId, long reservationId, LocalDate dueDate) {
        service.changeDueDate(userId, reservationId, dueDate);
    }

    private void limit(RateLimit limit, String key) {
        if (!limiter.tryAcquire(limit, key)) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
    }
}
