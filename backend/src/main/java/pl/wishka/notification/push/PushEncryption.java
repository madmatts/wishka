package pl.wishka.notification.push;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import nl.martijndwars.webpush.AbstractPushService;
import nl.martijndwars.webpush.Encoding;
import nl.martijndwars.webpush.HttpRequest;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.Urgency;
import org.jose4j.lang.JoseException;
import pl.wishka.common.config.AppProperties;

/** Encrypts a payload for one browser (RFC 8291) and signs the request (VAPID, RFC 8292). Sends nothing itself. */
class PushEncryption extends AbstractPushService<PushEncryption> {

    /** How long the push service keeps a notification for a device that is off. */
    private static final Duration TTL = Duration.ofDays(2);

    PushEncryption(AppProperties.Push vapid) throws GeneralSecurityException {
        super(vapid.publicKey(), vapid.privateKey(), vapid.subject());
    }

    HttpRequest request(PushSubscriptions.Subscription subscription, String payload)
            throws GeneralSecurityException, IOException, JoseException {
        Notification notification = Notification.builder()
                .endpoint(subscription.endpoint())
                .userPublicKey(subscription.p256dh())
                .userAuth(subscription.auth())
                .payload(payload.getBytes(StandardCharsets.UTF_8))
                .ttl((int) TTL.toSeconds())
                .urgency(Urgency.NORMAL)
                .build();
        return prepareRequest(notification, Encoding.AES128GCM);
    }
}
