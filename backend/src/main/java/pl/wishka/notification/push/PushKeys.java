package pl.wishka.notification.push;

import java.security.GeneralSecurityException;
import java.security.Provider;
import java.security.Security;
import java.util.Base64;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

/** Checks the keys a browser sends with its subscription, so a bad one is refused at once and not on every send. */
final class PushKeys {

    private static final int AUTH_BYTES = 16;
    /** An uncompressed P-256 point. */
    private static final int POINT_BYTES = 65;

    private PushKeys() {}

    /** The web-push library looks the provider up by name. Added last, so nothing else changes. */
    static void registerProvider() {
        Provider provider = new BouncyCastleProvider();
        if (Security.getProvider(provider.getName()) == null) {
            Security.addProvider(provider);
        }
    }

    static boolean valid(String p256dh, String auth) {
        registerProvider();
        try {
            Utils.loadPublicKey(p256dh);
            return Base64.getUrlDecoder().decode(p256dh).length == POINT_BYTES
                    && Base64.getUrlDecoder().decode(auth).length == AUTH_BYTES;
        } catch (GeneralSecurityException | RuntimeException e) {
            return false;
        }
    }
}
