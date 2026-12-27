package pl.wishka.notification.application;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.notification.api.NotificationType;

/**
 * Which event types reach a user on which channel (CLAUDE.md §3). Everything is on until the user turns it off; account
 * emails ({@link NotificationType#mandatory()}) can't be turned off and aren't listed.
 */
@Service
public class NotificationPreferences {

    /** One row of the settings table. */
    public record Preference(NotificationType type, boolean email, boolean inApp, boolean push) {

        private boolean isOn(Channel channel) {
            return switch (channel) {
                case EMAIL -> email;
                case IN_APP -> inApp;
                case PUSH -> push;
            };
        }
    }

    private record Off(String type, String channel) {}

    private final JdbcTemplate jdbc;

    public NotificationPreferences(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Every type the user can configure, in the order of {@link NotificationType}. */
    @Transactional(readOnly = true)
    public List<Preference> of(long userId) {
        Set<Off> off = new HashSet<>(jdbc.query(
                "select event_type, channel from notification_preferences where user_id = ? and not enabled",
                (rs, rowNum) -> new Off(rs.getString("event_type"), rs.getString("channel")),
                userId));
        return Arrays.stream(NotificationType.values())
                .filter(type -> !type.mandatory())
                .map(type -> new Preference(
                        type,
                        !off.contains(new Off(type.name(), Channel.EMAIL.name())),
                        !off.contains(new Off(type.name(), Channel.IN_APP.name())),
                        !off.contains(new Off(type.name(), Channel.PUSH.name()))))
                .toList();
    }

    /** Saves the given rows; types that aren't mentioned stay as they were. */
    @Transactional
    public void update(long userId, List<Preference> changes) {
        for (Preference change : changes) {
            if (change.type().mandatory()) {
                throw new ApiException(ErrorCode.VALIDATION_FAILED);
            }
            for (Channel channel : Channel.values()) {
                jdbc.update("""
                        insert into notification_preferences (user_id, event_type, channel, enabled)
                        values (?, ?, ?, ?)
                        on conflict (user_id, event_type, channel) do update set enabled = excluded.enabled
                        """, userId, change.type().name(), channel.name(), change.isOn(channel));
            }
        }
    }

    /** {@code userId} is {@code null} for a recipient without an account: they have no preferences. */
    boolean allows(@Nullable Long userId, NotificationType type, Channel channel) {
        if (userId == null || type.mandatory()) {
            return true;
        }
        return jdbc
                .queryForList(
                        "select enabled from notification_preferences where user_id = ? and event_type = ? and channel = ?",
                        Boolean.class,
                        userId,
                        type.name(),
                        channel.name())
                .stream()
                .allMatch(Boolean::booleanValue);
    }
}
