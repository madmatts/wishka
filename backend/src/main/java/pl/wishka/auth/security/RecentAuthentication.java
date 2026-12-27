package pl.wishka.auth.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;

/**
 * Remembers in the session that the user has just proved who they are, for actions that can't be undone. An open
 * session alone isn't enough for those: it may be a phone left on the table.
 */
@Component
public class RecentAuthentication {

    static final Duration VALID = Duration.ofMinutes(10);

    private static final String ATTRIBUTE = "wishka.reauthenticated";

    private final Clock clock;

    public RecentAuthentication(Clock clock) {
        this.clock = clock;
    }

    public void confirm(HttpServletRequest request, long userId) {
        // With the user id: the session may later belong to someone else who logs in here.
        request.getSession()
                .setAttribute(ATTRIBUTE, userId + ":" + clock.instant().toEpochMilli());
    }

    public boolean isRecent(HttpServletRequest request, long userId) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(ATTRIBUTE) instanceof String confirmed)) {
            return false;
        }
        String prefix = userId + ":";
        return confirmed.startsWith(prefix)
                && Instant.ofEpochMilli(Long.parseLong(confirmed.substring(prefix.length())))
                        .isAfter(clock.instant().minus(VALID));
    }
}
