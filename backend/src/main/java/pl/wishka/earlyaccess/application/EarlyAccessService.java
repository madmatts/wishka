package pl.wishka.earlyaccess.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.i18n.SupportedLocales;
import pl.wishka.common.ratelimit.EmailRateLimiter;
import pl.wishka.common.security.TokenHasher;
import pl.wishka.earlyaccess.domain.EarlyAccessSignup;
import pl.wishka.earlyaccess.domain.EarlyAccessSignupRepository;
import pl.wishka.earlyaccess.domain.SignupStatus;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;

/**
 * Early-access sign-ups with double opt-in. The form never reveals whether an address is already on the list: every
 * sign-up looks the same to the caller, and an already confirmed address gets no new email.
 */
@Service
@Transactional(readOnly = true)
public class EarlyAccessService {

    private static final Logger log = LoggerFactory.getLogger(EarlyAccessService.class);

    private final EarlyAccessSignupRepository signups;
    private final NotificationPublisher notifications;
    private final EmailRateLimiter emailLimiter;
    private final EarlyAccessLinks links;
    private final EarlyAccessCalendar calendar;
    private final EarlyAccessProperties properties;
    private final Clock clock;

    public EarlyAccessService(
            EarlyAccessSignupRepository signups,
            NotificationPublisher notifications,
            EmailRateLimiter emailLimiter,
            EarlyAccessLinks links,
            EarlyAccessCalendar calendar,
            EarlyAccessProperties properties,
            Clock clock) {
        this.signups = signups;
        this.notifications = notifications;
        this.emailLimiter = emailLimiter;
        this.links = links;
        this.calendar = calendar;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * New address → {@code PENDING} + confirmation email. Pending address → new link (the old one stops working).
     * Confirmed or invited address → nothing. Over the per-email limit → nothing.
     */
    @Transactional
    public void signUp(String rawEmail, Locale requestedLocale) {
        String email = normalizeEmail(rawEmail);
        Locale locale = SupportedLocales.normalize(requestedLocale);
        Optional<EarlyAccessSignup> existing = signups.findByEmail(email);
        if (existing.isPresent() && existing.get().status() != SignupStatus.PENDING) {
            return;
        }
        if (!emailLimiter.tryAcquire(EarlyAccessLimits.CONFIRMATION_PER_EMAIL, email)) {
            return;
        }
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.confirmValidity());
        TokenHasher.Token token = TokenHasher.generate();
        EarlyAccessSignup signup;
        if (existing.isPresent()) {
            signup = existing.get();
            signup.renewConfirmation(token.hash(), locale, now, expiresAt);
        } else {
            signup = signups.save(new EarlyAccessSignup(email, locale, token.hash(), now, expiresAt));
        }
        notifications.publish(NotificationEvent.of(
                NotificationType.EARLY_ACCESS_CONFIRMATION,
                Recipient.email(email, locale),
                Map.of("actionUrl", links.confirm(token.raw()))));
    }

    /** Confirms a sign-up; an unknown or expired link is {@code TOKEN_INVALID_OR_EXPIRED}. */
    @Transactional
    public void confirm(String rawToken) {
        Instant now = clock.instant();
        boolean confirmed = signups.findByConfirmTokenHash(TokenHasher.hash(rawToken))
                .map(signup -> signup.confirm(now))
                .orElse(false);
        if (!confirmed) {
            throw new ApiException(ErrorCode.TOKEN_INVALID_OR_EXPIRED);
        }
    }

    /** Deletes the address. Always succeeds: an unknown token means it's already gone. */
    @Transactional
    public void unsubscribe(String rawToken) {
        signups.findByUnsubscribeTokenHash(TokenHasher.hash(rawToken)).ifPresent(signups::delete);
    }

    /** D-47: the person deleted their account. */
    @Transactional
    public void forget(Set<String> addresses) {
        signups.deleteByEmailIn(addresses);
    }

    /** D-42: unconfirmed addresses are deleted as soon as their confirm link expires. */
    @Transactional
    public int deleteExpiredPending() {
        return signups.deleteExpiredPending(clock.instant());
    }

    /**
     * D-42: after the launch date every address is deleted, except confirmed ones that were never invited. Those stay
     * (and are reported) until the invitation command has run, so nobody loses an invitation silently.
     *
     * @return number of deleted rows; 0 before the end of the launch date
     */
    @Transactional
    public int purgeAfterLaunch() {
        if (calendar.includes(clock.instant())) {
            return 0;
        }
        int deleted = signups.deleteByStatusIn(List.of(SignupStatus.PENDING, SignupStatus.INVITED));
        long waiting = signups.countByStatus(SignupStatus.CONFIRMED);
        if (waiting > 0) {
            log.warn(
                    "{} confirmed early-access addresses were never invited and are kept until the invitation command "
                            + "runs (docs/early-access-runbook.md, Launch day)",
                    waiting);
        }
        return deleted;
    }

    static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
