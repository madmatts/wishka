package pl.wishka.notification.inapp;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** The recipient's own notifications, newest first. Every query is scoped to the user. */
@Service
@Transactional(readOnly = true)
public class NotificationCenter {

    static final int PAGE_SIZE = 20;

    private static final TypeReference<Map<String, String>> PARAMS = new TypeReference<>() {};

    /**
     * @param type the frontend translates it, with {@code params}
     * @param path page of the app to open
     */
    public record InAppNotification(
            long id, String type, Map<String, String> params, String path, boolean read, Instant createdAt) {}

    /** @param nextBefore pass it as {@code before} to get older ones; {@code null} at the end */
    public record NotificationPage(List<InAppNotification> notifications, Long nextBefore, long unreadCount) {}

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final Clock clock;

    public NotificationCenter(JdbcTemplate jdbc, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.json = json;
        this.clock = clock;
    }

    /** One page, older than the notification {@code before} (so new arrivals don't shift the pages). */
    public NotificationPage page(long userId, long before) {
        List<InAppNotification> found = jdbc.query(
                """
                select id, type, params::text as params, path, read_at is not null as read, created_at
                from notifications where user_id = ? and id < ? order by id desc limit ?
                """,
                (rs, rowNum) -> new InAppNotification(
                        rs.getLong("id"),
                        rs.getString("type"),
                        json.readValue(rs.getString("params"), PARAMS),
                        rs.getString("path"),
                        rs.getBoolean("read"),
                        rs.getTimestamp("created_at").toInstant()),
                userId,
                before,
                PAGE_SIZE + 1);
        boolean more = found.size() > PAGE_SIZE;
        List<InAppNotification> page = more ? found.subList(0, PAGE_SIZE) : found;
        return new NotificationPage(page, more ? page.getLast().id() : null, unreadCount(userId));
    }

    public long unreadCount(long userId) {
        Long count = jdbc.queryForObject(
                "select count(*) from notifications where user_id = ? and read_at is null", Long.class, userId);
        return count == null ? 0 : count;
    }

    /** Reading it again changes nothing. Someone else's notification is {@code NOT_FOUND}. */
    @Transactional
    public void markRead(long userId, long id) {
        int found = jdbc.update(
                "update notifications set read_at = coalesce(read_at, ?) where id = ? and user_id = ?",
                Timestamp.from(clock.instant()),
                id,
                userId);
        if (found == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND);
        }
    }

    @Transactional
    public void markAllRead(long userId) {
        jdbc.update(
                "update notifications set read_at = ? where user_id = ? and read_at is null",
                Timestamp.from(clock.instant()),
                userId);
    }
}
