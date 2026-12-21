package pl.wishka.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.TestClient;

/** Spoiler protection, layer 3: even a buggy caller can't tell the owner about a reservation. */
class OutboxRecipientGuardIT extends AbstractIntegrationTest {

    @Autowired
    NotificationPublisher publisher;

    @Autowired
    TransactionTemplate transactions;

    @Test
    void aReservationEventForTheItemsOwnerIsNeitherStoredNorDelivered() throws Exception {
        String email = uniqueEmail();
        TestClient owner = client().registered(email, "kot-w-butach-27");
        String item = owner.post("/api/me/items", "{\"name\":\"Puzzle\",\"priority\":\"MUST_HAVE\"}")
                .getResponse()
                .getContentAsString();
        String itemId = JsonPath.read(item, "$.id").toString();
        long ownerId = jdbc.queryForObject("select id from users where email = ?", Long.class, email);

        for (NotificationType type : NotificationType.values()) {
            if (type.aboutReservation()) {
                assertBlocked(type, Recipient.user(ownerId), Map.of(NotificationEvent.ITEM_ID, itemId));
                assertBlocked(type, Recipient.user(ownerId), Map.of());
            }
        }

        // One that got past the first check somehow: the dispatcher refuses it.
        jdbc.update("""
                insert into outbox_events (type, recipient_user_id, payload)
                values ('RESERVATION_CONFIRMED', ?, ?::jsonb)""", ownerId, "{\"itemId\":\"" + itemId + "\"}");
        assertThat(deliverMailTo(email)).noneMatch(mail -> subject(mail).contains("Rezerwacja"));
        assertThat(jdbc.queryForObject(
                        "select status from outbox_events where type = 'RESERVATION_CONFIRMED' and recipient_user_id = ?",
                        String.class,
                        ownerId))
                .isEqualTo("FAILED");
    }

    private void assertBlocked(NotificationType type, Recipient recipient, Map<String, String> params) {
        assertThatThrownBy(() -> transactions.executeWithoutResult(
                        status -> publisher.publish(NotificationEvent.of(type, recipient, params))))
                .as(type.name())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Spoiler");
    }

    private static String subject(jakarta.mail.internet.MimeMessage mail) {
        return pl.wishka.support.Mails.subject(mail);
    }
}
