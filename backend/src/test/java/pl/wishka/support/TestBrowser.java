package pl.wishka.support;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Security;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import nl.martijndwars.webpush.Utils;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.jdbc.core.JdbcTemplate;

/** A browser with a push subscription at the pretend push service ({@link TestShop}); it can read what it receives. */
public final class TestBrowser {

    /** The server's key pair for this test run. */
    public static final Vapid VAPID;

    public record Vapid(String publicKey, String privateKey) {}

    static {
        Security.addProvider(new BouncyCastleProvider());
        KeyPair pair = keyPair();
        VAPID = new Vapid(base64(Utils.encode((ECPublicKey) pair.getPublic())), base64(Utils.encode((ECPrivateKey)
                pair.getPrivate())));
    }

    private final String name = UUID.randomUUID().toString();
    private final KeyPair keys = keyPair();
    private final byte[] auth = new byte[16];

    public TestBrowser() {
        new SecureRandom().nextBytes(auth);
    }

    public String p256dh() {
        return base64(Utils.encode((ECPublicKey) keys.getPublic()));
    }

    public String auth() {
        return base64(auth);
    }

    /** The body of {@code POST /api/push/subscriptions}, with an https endpoint that is never called. */
    public String subscriptionJson() {
        return """
                {"endpoint":"%s","keys":{"p256dh":"%s","auth":"%s"}}""".formatted(httpsEndpoint(), p256dh(), auth());
    }

    public String httpsEndpoint() {
        return "https://push.example.com/" + name;
    }

    /** Subscribes past the API (which insists on https); the push service will answer with {@code status}. */
    public void register(JdbcTemplate jdbc, long userId, int status) {
        jdbc.update(
                "insert into push_subscriptions (user_id, endpoint, p256dh, auth) values (?, ?, ?, ?)",
                userId,
                TestShop.get().url("/push/" + status + "/" + name),
                p256dh(),
                auth());
    }

    /** Raw requests the push service got for this browser. */
    public List<TestShop.Push> requests() {
        return TestShop.get().pushesTo(name);
    }

    /** The decrypted notifications. */
    public List<String> received() {
        return requests().stream().map(push -> decrypt(push.body())).toList();
    }

    /** What a real browser does (RFC 8291 and RFC 8188), written here independently of the library under test. */
    private String decrypt(byte[] body) {
        ByteBuffer buffer = ByteBuffer.wrap(body);
        byte[] salt = next(buffer, 16);
        buffer.getInt(); // record size: there is only one record
        byte[] serverKey = next(buffer, buffer.get());
        byte[] encrypted = next(buffer, buffer.remaining());
        try {
            KeyAgreement ecdh = KeyAgreement.getInstance("ECDH", BouncyCastleProvider.PROVIDER_NAME);
            ecdh.init(keys.getPrivate());
            ecdh.doPhase(Utils.loadPublicKey(serverKey), true);
            byte[] ours = Utils.encode((ECPublicKey) keys.getPublic());
            byte[] secret = hkdf(auth, ecdh.generateSecret(), 32, "WebPush: info\0".getBytes(UTF_8), ours, serverKey);
            byte[] key = hkdf(salt, secret, 16, "Content-Encoding: aes128gcm\0".getBytes(UTF_8));
            byte[] nonce = hkdf(salt, secret, 12, "Content-Encoding: nonce\0".getBytes(UTF_8));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            String padded = new String(cipher.doFinal(encrypted), UTF_8);
            return padded.substring(0, padded.lastIndexOf('\u0002'));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] next(ByteBuffer buffer, int length) {
        byte[] bytes = new byte[length];
        buffer.get(bytes);
        return bytes;
    }

    private static byte[] hkdf(byte[] salt, byte[] input, int length, byte[]... info) throws GeneralSecurityException {
        Mac extract = Mac.getInstance("HmacSHA256");
        extract.init(new SecretKeySpec(salt, "HmacSHA256"));
        Mac expand = Mac.getInstance("HmacSHA256");
        expand.init(new SecretKeySpec(extract.doFinal(input), "HmacSHA256"));
        for (byte[] part : info) {
            expand.update(part);
        }
        expand.update((byte) 1);
        return Arrays.copyOf(expand.doFinal(), length);
    }

    private static KeyPair keyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("ECDH", BouncyCastleProvider.PROVIDER_NAME);
            generator.initialize(new ECGenParameterSpec("prime256v1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
