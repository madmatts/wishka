package pl.wishka.earlyaccess.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class EarlyAccessCalendarTest {

    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private final EarlyAccessCalendar calendar = new EarlyAccessCalendar(new EarlyAccessProperties(
            true, LocalDate.of(2026, 12, 11), WARSAW, Duration.ofHours(48), 60, false, false, false));

    @Test
    void launchDayEndsAtMidnightInWarsaw() {
        // Warsaw is UTC+1 in December: midnight 12.12 local = 23:00 UTC on 11.12
        assertThat(calendar.endOfLaunchDay()).isEqualTo(Instant.parse("2026-12-11T23:00:00Z"));
    }

    @Test
    void accountsCreatedUntilTheEndOfTheLaunchDayAreEarlyAccess() {
        assertThat(calendar.includes(Instant.parse("2026-12-05T10:00:00Z"))).isTrue();
        assertThat(calendar.includes(Instant.parse("2026-12-11T22:59:59Z"))).isTrue(); // 23:59:59 in Warsaw
    }

    @Test
    void accountsCreatedFromMidnightAfterTheLaunchDayAreNot() {
        assertThat(calendar.includes(Instant.parse("2026-12-11T23:00:00Z"))).isFalse(); // 00:00 on 12.12 in Warsaw
        assertThat(calendar.includes(Instant.parse("2027-03-01T12:00:00Z"))).isFalse();
    }

    @Test
    void launchDayIsReachedAtMidnightInWarsaw() {
        assertThat(calendar.launchDayReached(Instant.parse("2026-12-10T22:59:59Z")))
                .isFalse(); // 23:59:59 on 10.12
        assertThat(calendar.launchDayReached(Instant.parse("2026-12-10T23:00:00Z")))
                .isTrue(); // 00:00 on 11.12
        assertThat(calendar.launchDayReached(Instant.parse("2026-12-20T12:00:00Z")))
                .isTrue();
    }
}
