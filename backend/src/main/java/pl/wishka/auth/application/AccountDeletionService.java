package pl.wishka.auth.application;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import pl.wishka.auth.security.SessionTerminator;
import pl.wishka.common.config.AppProperties;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.ratelimit.EmailRateLimiter;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

/** Deletes an account at once and for good (D-25, D-47). There is no waiting period and no way back. */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private final UserAccounts users;
    private final PasswordEncoder passwords;
    private final EmailRateLimiter limiter;
    private final NotificationPublisher notifications;
    private final SessionTerminator sessions;
    private final TransactionTemplate transactions;
    private final AppProperties app;

    public AccountDeletionService(
            UserAccounts users,
            PasswordEncoder passwords,
            EmailRateLimiter limiter,
            NotificationPublisher notifications,
            SessionTerminator sessions,
            TransactionTemplate transactions,
            AppProperties app) {
        this.users = users;
        this.passwords = passwords;
        this.limiter = limiter;
        this.notifications = notifications;
        this.sessions = sessions;
        this.transactions = transactions;
        this.app = app;
    }

    /** Checks the password again. An account without one confirms with Google. */
    public void checkPassword(long userId, String password) {
        UserAccount account = account(userId);
        if (limiter.isExhausted(AuthLimits.REAUTHENTICATION_PER_EMAIL, account.email())) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
        if (!account.hasPassword() || !passwords.matches(password, account.passwordHash())) {
            limiter.increment(AuthLimits.REAUTHENTICATION_PER_EMAIL, account.email());
            throw new ApiException(ErrorCode.CURRENT_PASSWORD_INVALID);
        }
        limiter.reset(AuthLimits.REAUTHENTICATION_PER_EMAIL, account.email());
    }

    public void delete(long userId) {
        transactions.executeWithoutResult(status -> {
            UserAccount account = account(userId);
            String email = account.email();
            Locale locale = account.locale();
            users.delete(userId);
            limiter.forget(Set.of(email));
            // Last, so it isn't deleted with the other events for this address.
            notifications.publish(NotificationEvent.of(
                    NotificationType.ACCOUNT_DELETED,
                    Recipient.email(email, locale),
                    Map.of("actionUrl", "mailto:" + app.contactEmail())));
        });
        sessions.terminateAll(userId);
    }

    /** A restored backup brings back accounts that were deleted after it was made; they go again, without an email. */
    @EventListener(ApplicationReadyEvent.class)
    public void deleteRestoredAccounts() {
        for (long userId : users.findRestoredAfterDeletion()) {
            transactions.executeWithoutResult(status -> {
                String email = account(userId).email();
                users.delete(userId);
                limiter.forget(Set.of(email));
            });
            sessions.terminateAll(userId);
            log.warn("Deleted account {} again: it came back with a restored backup", userId);
        }
    }

    private UserAccount account(long userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }
}
