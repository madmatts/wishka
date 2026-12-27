package pl.wishka.notification.application;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.user.api.AccountDeleting;

/** Deletes notifications: after a while (D-46), and at once those about a person who deleted their account (D-47). */
@Component
public class NotificationCleanup {

    static final Duration KEEP_READ = Duration.ofDays(14);
    static final Duration KEEP_UNREAD = Duration.ofDays(90);
    /** Delivered and failed events; they hold names and addresses. */
    static final Duration KEEP_EVENTS = Duration.ofDays(30);

    private static final Logger log = LoggerFactory.getLogger(NotificationCleanup.class);

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public NotificationCleanup(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Scheduled(cron = "0 25 3 * * *", zone = "Europe/Warsaw")
    @Transactional
    public void deleteOld() {
        Instant now = clock.instant();
        int notifications = jdbc.update(
                "delete from notifications where read_at <= ? or (read_at is null and created_at <= ?)",
                Timestamp.from(now.minus(KEEP_READ)),
                Timestamp.from(now.minus(KEEP_UNREAD)));
        int events = jdbc.update(
                "delete from outbox_events where status <> 'PENDING' and processed_at <= ?",
                Timestamp.from(now.minus(KEEP_EVENTS)));
        if (notifications + events > 0) {
            log.info("Deleted {} old notifications and {} old outbox events", notifications, events);
        }
    }

    /**
     * What the account received goes with it (foreign keys). This is what others received about it, and what was sent to
     * its addresses. Outbox first: if the dispatcher is just delivering an event, this waits for it, and the second
     * statement then sees the notification it made.
     */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onAccountDeleting(AccountDeleting event) {
        long userId = event.userId();
        String addresses = textArray(event.addresses());
        jdbc.update("""
                delete from outbox_events where ? = any(mentions) or recipient_email::text = any(?::text[])
                    or exists (select 1 from jsonb_each_text(payload) p where lower(p.value) = any(?::text[]))
                """, userId, addresses, addresses);
        jdbc.update("""
                delete from notifications where ? = any(mentions)
                    or exists (select 1 from jsonb_each_text(params) p where lower(p.value) = any(?::text[]))
                """, userId, addresses);
    }

    /** A PostgreSQL array literal; quotes and backslashes are legal in addresses. */
    private static String textArray(Collection<String> values) {
        return values.stream()
                .map(value -> '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"')
                .collect(java.util.stream.Collectors.joining(",", "{", "}"));
    }
}
