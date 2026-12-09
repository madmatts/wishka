package pl.wishka.earlyaccess.application;

import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Component;
import pl.wishka.earlyaccess.api.EarlyAccessPeriod;

/** Date logic around the launch date, always in the configured zone (a "day" ends at midnight in Warsaw). */
@Component
public class EarlyAccessCalendar implements EarlyAccessPeriod {

    private final EarlyAccessProperties properties;

    public EarlyAccessCalendar(EarlyAccessProperties properties) {
        this.properties = properties;
    }

    /** Midnight after the launch date: the first moment that is no longer early access. */
    public Instant endOfLaunchDay() {
        return properties
                .launchDate()
                .plusDays(1)
                .atStartOfDay(properties.zone())
                .toInstant();
    }

    @Override
    public boolean includes(Instant instant) {
        return instant.isBefore(endOfLaunchDay());
    }

    /** Whether the launch date has come (the invitations may be sent from this day on). */
    public boolean launchDayReached(Instant now) {
        return !LocalDate.ofInstant(now, properties.zone()).isBefore(properties.launchDate());
    }
}
