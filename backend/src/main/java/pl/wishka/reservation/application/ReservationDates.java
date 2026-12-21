package pl.wishka.reservation.application;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.jspecify.annotations.Nullable;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;

/** Due dates are calendar days in Polish time, the product's audience: a reservation lasts until the end of its day. */
final class ReservationDates {

    static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private static final int DEFAULT_DAYS = 7;
    /** So nobody blocks an item forever. An occasion further away still counts. */
    private static final int MAX_YEARS = 1;

    private static final LocalTime REMINDER_TIME = LocalTime.of(9, 0);

    private ReservationDates() {}

    static LocalDate day(Instant instant) {
        return instant.atZone(ZONE).toLocalDate();
    }

    static Instant endOf(LocalDate day) {
        return day.plusDays(1).atStartOfDay(ZONE).toInstant().minusSeconds(1);
    }

    /** The occasion if it's still ahead, otherwise in 7 days (D-37). */
    static LocalDate defaultDue(@Nullable LocalDate occasion, Instant now) {
        LocalDate today = day(now);
        return occasion != null && occasion.isAfter(today) ? occasion : today.plusDays(DEFAULT_DAYS);
    }

    static void check(LocalDate due, @Nullable LocalDate occasion, Instant now) {
        LocalDate today = day(now);
        LocalDate latest = today.plusYears(MAX_YEARS);
        if (occasion != null && occasion.isAfter(latest)) {
            latest = occasion;
        }
        if (due.isBefore(today) || due.isAfter(latest)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
    }

    /** The morning before the due date; {@code null} when that has already passed. */
    static @Nullable Instant reminder(LocalDate due, Instant now) {
        Instant reminder = due.minusDays(1).atTime(REMINDER_TIME).atZone(ZONE).toInstant();
        return reminder.isAfter(now) ? reminder : null;
    }
}
