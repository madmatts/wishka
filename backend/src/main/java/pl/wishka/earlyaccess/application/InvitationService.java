package pl.wishka.earlyaccess.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import pl.wishka.common.security.TokenHasher;
import pl.wishka.earlyaccess.domain.EarlyAccessSignup;
import pl.wishka.earlyaccess.domain.EarlyAccessSignupRepository;
import pl.wishka.earlyaccess.domain.SignupStatus;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;

/**
 * Queues the launch invitations (D-40): one outbox event per confirmed address, spread over time at
 * {@code inviteRatePerMinute}, each address marked {@code INVITED}. The running backend delivers them. Running it
 * again queues only addresses confirmed since the last run.
 */
@Service
public class InvitationService {

    static final int BATCH_SIZE = 100;

    private final EarlyAccessSignupRepository signups;
    private final NotificationPublisher notifications;
    private final EarlyAccessLinks links;
    private final EarlyAccessCalendar calendar;
    private final EarlyAccessProperties properties;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public InvitationService(
            EarlyAccessSignupRepository signups,
            NotificationPublisher notifications,
            EarlyAccessLinks links,
            EarlyAccessCalendar calendar,
            EarlyAccessProperties properties,
            TransactionTemplate transactions,
            Clock clock) {
        this.signups = signups;
        this.notifications = notifications;
        this.links = links;
        this.calendar = calendar;
        this.properties = properties;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * @param dryRun only count, queue nothing
     * @param allowBeforeLaunch skip the launch-date guard
     * @throws IllegalStateException before the launch date (unless allowed)
     */
    public InvitationRun queueInvitations(boolean dryRun, boolean allowBeforeLaunch) {
        Instant start = clock.instant();
        if (!allowBeforeLaunch && !calendar.launchDayReached(start)) {
            throw new IllegalStateException("The launch date " + properties.launchDate()
                    + " hasn't come yet; invitations can't be sent before it");
        }
        long waiting = signups.countByStatus(SignupStatus.CONFIRMED);
        if (dryRun) {
            return new InvitationRun(waiting, 0, deliveryTime(waiting));
        }
        int queued = 0;
        int batch;
        do {
            int offset = queued;
            Integer count = transactions.execute(status -> queueBatch(start, offset));
            batch = count == null ? 0 : count;
            queued += batch;
        } while (batch == BATCH_SIZE);
        return new InvitationRun(waiting, queued, deliveryTime(queued));
    }

    private int queueBatch(Instant start, int alreadyQueued) {
        List<EarlyAccessSignup> batch =
                signups.findByStatusOrderByIdAsc(SignupStatus.CONFIRMED, PageRequest.of(0, BATCH_SIZE));
        Instant now = clock.instant();
        int position = alreadyQueued;
        for (EarlyAccessSignup signup : batch) {
            TokenHasher.Token unsubscribe = TokenHasher.generate();
            signup.markInvited(unsubscribe.hash(), now);
            notifications.publish(new NotificationEvent(
                    NotificationType.EARLY_ACCESS_INVITATION,
                    Recipient.email(signup.email(), signup.locale()),
                    Map.of(
                            "actionUrl",
                            links.register(),
                            "unsubscribeUrl",
                            links.unsubscribe(unsubscribe.raw()),
                            NotificationEvent.ONE_CLICK_UNSUBSCRIBE_URL,
                            links.oneClickUnsubscribe(unsubscribe.raw())),
                    "early-access-invite:" + signup.id(),
                    start.plus(spacing().multipliedBy(position)),
                    Set.of()));
            position++;
        }
        signups.saveAll(batch);
        return batch.size();
    }

    private Duration spacing() {
        return Duration.ofMinutes(1).dividedBy(properties.inviteRatePerMinute());
    }

    private Duration deliveryTime(long count) {
        return spacing().multipliedBy(count);
    }

    /**
     * @param confirmed confirmed addresses waiting for an invitation when the run started
     * @param queued invitations queued by this run (0 for a dry run)
     * @param deliveryTime roughly how long delivery takes at the configured rate
     */
    public record InvitationRun(long confirmed, int queued, Duration deliveryTime) {}
}
