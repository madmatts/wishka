package pl.wishka.common.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pl.wishka.common.http.SafeHttpException.Reason;

/**
 * SSRF suite (CLAUDE.md §6). A local JDK HTTP server plays the shop; a fake DNS maps test host names to addresses.
 *
 * <p>Two clients: {@code strict} uses the production address rule, so the local server (127.0.0.1) is unreachable;
 * {@code lenient} additionally treats 127.0.0.1 as public so redirects, size and time limits can be exercised. The
 * server port is allowed in both, so the address rule is the only thing that can block {@code strict}.
 */
class SafeHttpClientTest {

    private static final long LIMIT = 64 * 1024;
    private static final InetAddress LOCAL = address("127.0.0.1");

    private HttpServer server;
    private int port;
    private final AtomicInteger hits = new AtomicInteger();
    private SafeHttpClient strict;
    private SafeHttpClient lenient;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(LOCAL, 0), 0);
        port = server.getAddress().getPort();
        server.createContext("/", exchange -> {
            hits.incrementAndGet();
            respond(exchange, 200, "hello");
        });
        server.createContext("/redirect-chain", exchange -> {
            int n = Integer.parseInt(exchange.getRequestURI().getQuery());
            redirect(exchange, n == 0 ? "/" : "/redirect-chain?" + (n - 1));
        });
        server.createContext("/to-internal", exchange -> redirect(exchange, "http://internal.test:" + port + "/"));
        server.createContext(
                "/to-metadata", exchange -> redirect(exchange, "http://169.254.169.254/latest/meta-data/"));
        server.createContext("/to-file", exchange -> redirect(exchange, "file:///etc/passwd"));
        server.createContext("/cookie", exchange -> {
            exchange.getResponseHeaders().add("Set-Cookie", "session=abc; Path=/");
            redirect(exchange, "/needs-cookie");
        });
        server.createContext("/needs-cookie", exchange -> {
            String cookie = exchange.getRequestHeaders().getFirst("Cookie");
            respond(exchange, cookie != null && cookie.contains("session=abc") ? 200 : 403, "cookie");
        });
        server.createContext("/big", exchange -> {
            exchange.sendResponseHeaders(200, 0); // chunked, no Content-Length
            try (OutputStream out = exchange.getResponseBody()) {
                byte[] chunk = new byte[8192];
                for (int i = 0; i < 20; i++) {
                    out.write(chunk);
                }
            }
        });
        server.createContext("/big-declared", exchange -> {
            exchange.sendResponseHeaders(200, LIMIT * 10);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(new byte[1024]);
                out.flush();
            } catch (IOException ignored) {
                // client stops reading after the headers
            }
        });
        server.createContext("/gzip-bomb", exchange -> {
            byte[] bomb = gzip(new byte[5 * 1024 * 1024]);
            exchange.getResponseHeaders().add("Content-Encoding", "gzip");
            exchange.sendResponseHeaders(200, bomb.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bomb);
            }
        });
        server.createContext("/slow", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                for (int i = 0; i < 50; i++) {
                    out.write('x');
                    out.flush();
                    Thread.sleep(100);
                }
            } catch (InterruptedException | IOException ignored) {
                // client went away
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());
        server.start();

        Map<String, InetAddress[]> dns = Map.of(
                "shop.test", new InetAddress[] {LOCAL},
                "cafe.be", new InetAddress[] {LOCAL},
                "internal.test", new InetAddress[] {address("10.0.0.5")},
                "mixed.test", new InetAddress[] {LOCAL, address("192.168.1.10")});
        SafeHttpClient.HostResolver fakeDns = host -> {
            InetAddress[] found = dns.get(host);
            if (found != null) {
                return found;
            }
            if (host.endsWith(".test")) {
                throw new UnknownHostException(host);
            }
            return InetAddress.getAllByName(host); // literals and "localhost"
        };
        strict = client(fakeDns, AddressPolicy::isPublic, Duration.ofSeconds(2));
        lenient = client(fakeDns, a -> a.equals(LOCAL) || AddressPolicy.isPublic(a), Duration.ofSeconds(1));
    }

    @AfterEach
    void stop() throws IOException {
        server.stop(0);
        strict.close();
        lenient.close();
    }

    @Test
    void fetchesAnAllowedHost() {
        FetchResponse response = lenient.get(url("shop.test", "/"), LIMIT, Map.of());

        assertThat(response.status()).isEqualTo(200);
        assertThat(new String(response.body(), StandardCharsets.UTF_8)).isEqualTo("hello");
    }

    @Test
    void hexLookingDomainNamesAreNotMistakenForNumbers() {
        assertThat(lenient.get(url("cafe.be", "/"), LIMIT, Map.of()).status()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "localhost", "[::1]", "127.0.0.2", "0.0.0.0", "[::ffff:127.0.0.1]"})
    void loopbackIsRejectedWithoutContactingIt(String host) {
        assertRejected(strict, "http://" + host + ":" + port + "/", Reason.URL_NOT_ALLOWED);
        assertThat(hits).hasValue(0);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "http://169.254.169.254/latest/meta-data/",
                "http://10.0.0.1/",
                "http://172.16.5.4/",
                "http://192.168.0.1/",
                "http://100.64.0.1/",
                "http://[fd00::1]/",
                "http://[fe80::1]/",
                "https://internal.test/",
                "https://mixed.test/"
            })
    void privateAndMetadataAddressesAreRejected(String url) {
        assertRejected(strict, url, Reason.URL_NOT_ALLOWED);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "2130706433",
                "0x7f000001",
                "0177.0.0.1",
                "017700000001",
                "127.1",
                "0x7f.0.0.1",
                "127.000.000.001"
            })
    void obfuscatedLoopbackFormsNeverReachTheServer(String host) {
        assertThatThrownBy(() -> strict.get(URI.create("http://" + host + ":" + port + "/"), LIMIT, Map.of()))
                .isInstanceOf(SafeHttpException.class)
                .extracting(e -> ((SafeHttpException) e).reason())
                .isIn(Reason.URL_NOT_ALLOWED, Reason.UNKNOWN_HOST);
        assertThat(hits).hasValue(0);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "file:///etc/passwd",
                "gopher://shop.test/",
                "ftp://shop.test/",
                "jar:http://shop.test/x.jar!/",
                "http://user:pass@shop.test/",
                "http://shop.test:8080/",
                "http://shop.test:22/",
                "//shop.test/"
            })
    void unsupportedSchemesPortsAndCredentialsAreRejected(String url) {
        assertRejected(lenient, url, Reason.URL_NOT_ALLOWED);
    }

    @Test
    void defaultPortsOnlyInProduction() {
        try (SafeHttpClient production =
                new SafeHttpClient(properties(Set.of(80, 443), Duration.ofSeconds(2)), Clock.systemUTC())) {
            assertRejected(production, "http://example.com:8080/", Reason.URL_NOT_ALLOWED);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void redirectToAPrivateAddressIsRejected() {
        assertRejected(lenient, url("shop.test", "/to-internal").toString(), Reason.URL_NOT_ALLOWED);
        assertRejected(lenient, url("shop.test", "/to-metadata").toString(), Reason.URL_NOT_ALLOWED);
        assertRejected(lenient, url("shop.test", "/to-file").toString(), Reason.URL_NOT_ALLOWED);
    }

    @Test
    void followsAtMostThreeRedirects() {
        assertThat(lenient.get(url("shop.test", "/redirect-chain?2"), LIMIT, Map.of())
                        .status())
                .isEqualTo(200);
        assertRejected(lenient, url("shop.test", "/redirect-chain?3").toString(), Reason.TOO_MANY_REDIRECTS);
    }

    @Test
    void cookiesSurviveRedirectsWithinOneFetch() {
        assertThat(lenient.get(url("shop.test", "/cookie"), LIMIT, Map.of()).status())
                .isEqualTo(200);
    }

    @Test
    void addressIsCheckedAgainWhenConnecting() {
        AtomicInteger lookups = new AtomicInteger();
        SafeHttpClient.HostResolver rebinding =
                host -> new InetAddress[] {lookups.incrementAndGet() == 1 ? LOCAL : address("10.0.0.5")};
        try (SafeHttpClient client =
                client(rebinding, a -> a.equals(LOCAL) || AddressPolicy.isPublic(a), Duration.ofSeconds(2))) {
            assertRejected(client, url("rebind.test", "/").toString(), Reason.URL_NOT_ALLOWED);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        assertThat(hits).hasValue(0);
    }

    @Test
    void oversizedBodiesAreCutOff() {
        assertRejected(lenient, url("shop.test", "/big").toString(), Reason.TOO_LARGE);
        assertRejected(lenient, url("shop.test", "/big-declared").toString(), Reason.TOO_LARGE);
        assertRejected(lenient, url("shop.test", "/gzip-bomb").toString(), Reason.TOO_LARGE);
    }

    @Test
    void slowServerHitsTheTotalTimeBudget() {
        long started = System.nanoTime();

        assertRejected(lenient, url("shop.test", "/slow").toString(), Reason.TIMEOUT);

        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofMillis(2500));
    }

    @Test
    void unknownHostIsReported() {
        assertRejected(lenient, "http://nope.test/", Reason.UNKNOWN_HOST);
    }

    private void assertRejected(SafeHttpClient client, String url, Reason reason) {
        assertThatThrownBy(() -> client.get(URI.create(url), LIMIT, Map.of()))
                .isInstanceOf(SafeHttpException.class)
                .extracting(e -> ((SafeHttpException) e).reason())
                .isEqualTo(reason);
    }

    private SafeHttpClient client(
            SafeHttpClient.HostResolver dns, Predicate<InetAddress> allowed, Duration totalTimeout) {
        return new SafeHttpClient(properties(Set.of(80, 443, port), totalTimeout), dns, allowed, Clock.systemUTC());
    }

    private static SafeHttpProperties properties(Set<Integer> ports, Duration totalTimeout) {
        return new SafeHttpProperties("WishkaTest/1.0", totalTimeout, Duration.ofSeconds(1), 3, ports);
    }

    private URI url(String host, String path) {
        return URI.create("http://" + host + ":" + port + path);
    }

    private static void redirect(HttpExchange exchange, String location) throws IOException {
        exchange.getResponseHeaders().add("Location", location);
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(data);
        }
        return bytes.toByteArray();
    }

    private static InetAddress address(String ip) {
        try {
            return InetAddress.getByName(ip);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(e);
        }
    }
}
