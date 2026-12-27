package pl.wishka.notification.push;

import java.net.URI;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.notification.api.PushDevices;

/** The browsers a user gets push notifications on. */
@Service
public class PushSubscriptions implements PushDevices {

    /** The oldest goes when another is added: a person has a few devices, not hundreds. */
    static final int MAX_PER_USER = 10;

    record Subscription(long id, String endpoint, String p256dh, String auth) {}

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public PushSubscriptions(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /**
     * Adds or refreshes a browser. An endpoint registered by another account moves to this one: on a shared tablet the
     * previous person's notifications must not appear to the next, who may own the reserved item (golden rule 1).
     */
    @Transactional
    public void save(long userId, String endpoint, String p256dh, String auth, @Nullable String userAgent) {
        requireHttps(endpoint);
        if (!PushKeys.valid(p256dh, auth)) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        jdbc.update(
                """
                insert into push_subscriptions (user_id, endpoint, p256dh, auth, user_agent, created_at)
                values (?, ?, ?, ?, ?, ?)
                on conflict (endpoint) do update
                set user_id = excluded.user_id, p256dh = excluded.p256dh, auth = excluded.auth,
                    user_agent = excluded.user_agent
                """,
                userId,
                endpoint,
                p256dh,
                auth,
                userAgent == null || userAgent.length() <= 300 ? userAgent : userAgent.substring(0, 300),
                Timestamp.from(clock.instant()));
        jdbc.update("""
                delete from push_subscriptions where user_id = ? and endpoint <> ? and id not in (
                    select id from push_subscriptions where user_id = ? order by id desc limit ?)
                """, userId, endpoint, userId, MAX_PER_USER);
    }

    /** Removing an unknown or someone else's browser changes nothing. */
    @Transactional
    public void remove(long userId, String endpoint) {
        jdbc.update("delete from push_subscriptions where user_id = ? and endpoint = ?", userId, endpoint);
    }

    @Override
    @Transactional
    public void forgetAll(long userId) {
        jdbc.update("delete from push_subscriptions where user_id = ?", userId);
    }

    List<Subscription> of(long userId) {
        return jdbc.query(
                "select id, endpoint, p256dh, auth from push_subscriptions where user_id = ? order by id",
                (rs, rowNum) -> new Subscription(
                        rs.getLong("id"), rs.getString("endpoint"), rs.getString("p256dh"), rs.getString("auth")),
                userId);
    }

    void delivered(Subscription subscription) {
        jdbc.update(
                "update push_subscriptions set last_success_at = ? where id = ?",
                Timestamp.from(clock.instant()),
                subscription.id());
    }

    void gone(Subscription subscription) {
        jdbc.update("delete from push_subscriptions where id = ?", subscription.id());
    }

    /** The address itself is checked on every send, by {@code SafeHttpClient}. */
    private static void requireHttps(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null) {
                return;
            }
        } catch (IllegalArgumentException notAUri) {
            // falls through
        }
        throw new ApiException(ErrorCode.URL_NOT_ALLOWED);
    }
}
