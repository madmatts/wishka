package pl.wishka.common.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.cookie.BasicCookieStore;
import org.apache.hc.client5.http.cookie.StandardCookieSpec;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import org.jspecify.annotations.Nullable;

/**
 * The only way the backend calls a URL supplied by a user (CLAUDE.md golden rule 6 and §6).
 *
 * <ul>
 *   <li>http/https only, ports from {@link SafeHttpProperties#allowedPorts()}, no credentials in the URL;
 *   <li>every host name is resolved by our {@link DnsResolver}, which rejects the whole host if any address is not
 *       public, and the connection is made to exactly the addresses that were checked (no DNS rebinding);
 *   <li>redirects are followed manually, each target is checked again, at most {@code maxRedirects};
 *   <li>one total time budget for the whole fetch: when it runs out the request is aborted, so a server that trickles
 *       bytes ("slow loris") cannot hold a thread;
 *   <li>the body is read up to {@code maxBytes} after decompression (gzip bombs stop at the limit);
 *   <li>no system proxy, no automatic retries, cookies live only for one fetch (some shops set a cookie and redirect).
 * </ul>
 */
public class SafeHttpClient implements AutoCloseable {

    /** Resolves a host name to addresses; replaceable in tests. */
    @FunctionalInterface
    public interface HostResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static final int BUFFER = 8192;
    private static final Pattern NUMERIC_HOST =
            Pattern.compile("(?i)(?:0x[0-9a-f]*|\\d+)(?:\\.(?:0x[0-9a-f]*|\\d+))*\\.?");
    private static final Pattern CANONICAL_IPV4 =
            Pattern.compile("(?:(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)");

    private final SafeHttpProperties properties;
    private final HostResolver resolver;
    private final Predicate<InetAddress> addressAllowed;
    private final Clock clock;
    private final CloseableHttpClient http;
    private final ScheduledExecutorService watchdog;

    public SafeHttpClient(SafeHttpProperties properties, Clock clock) {
        this(properties, InetAddress::getAllByName, AddressPolicy::isPublic, clock);
    }

    /** For tests: a fake DNS and an address rule that also lets a local test server count as "public". */
    public SafeHttpClient(
            SafeHttpProperties properties, HostResolver resolver, Predicate<InetAddress> addressAllowed, Clock clock) {
        this.properties = properties;
        this.resolver = resolver;
        this.addressAllowed = addressAllowed;
        this.clock = clock;
        Timeout connect = Timeout.of(properties.connectTimeout());
        Timeout total = Timeout.of(properties.totalTimeout());
        var connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new CheckingDnsResolver())
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(connect)
                        .setSocketTimeout(total)
                        .build())
                .setMaxConnTotal(50)
                .setMaxConnPerRoute(4)
                .build();
        this.http = HttpClients.custom()
                .setConnectionManager(connections)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(connect)
                        .setResponseTimeout(total)
                        .setCookieSpec(StandardCookieSpec.RELAXED)
                        .build())
                .setUserAgent(properties.userAgent())
                .build();
        this.watchdog = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon().name("safe-http-watchdog").factory());
    }

    /**
     * Fetches {@code uri} with GET, following redirects safely.
     *
     * @param maxBytes body size limit after decompression
     * @param headers extra request headers (e.g. Accept, Accept-Language)
     * @throws SafeHttpException when the URL is not allowed or the fetch does not complete
     */
    public FetchResponse get(URI uri, long maxBytes, Map<String, String> headers) {
        Instant deadline = clock.instant().plus(properties.totalTimeout());
        HttpClientContext context = HttpClientContext.create();
        context.setCookieStore(new BasicCookieStore());
        URI current = checkUrl(uri);
        for (int redirects = 0; ; redirects++) {
            FetchResponse response = execute(new HttpGet(current), current, maxBytes, headers, context, deadline);
            String location = response.header("location").orElse(null);
            if (!isRedirect(response.status()) || location == null) {
                return response;
            }
            if (redirects >= properties.maxRedirects()) {
                throw new SafeHttpException(SafeHttpException.Reason.TOO_MANY_REDIRECTS, "Too many redirects: " + uri);
            }
            current = checkUrl(resolveLocation(current, location));
        }
    }

    /**
     * Sends {@code body} to {@code uri} with POST (Web Push: the browser names the endpoint). The same rules as for
     * {@link #get}, but a redirect is returned, never followed.
     */
    public FetchResponse post(URI uri, byte[] body, long maxBytes, Map<String, String> headers) {
        Instant deadline = clock.instant().plus(properties.totalTimeout());
        URI target = checkUrl(uri);
        HttpPost request = new HttpPost(target);
        request.setEntity(new ByteArrayEntity(body, null));
        return execute(request, target, maxBytes, headers, HttpClientContext.create(), deadline);
    }

    private FetchResponse execute(
            HttpUriRequestBase request,
            URI uri,
            long maxBytes,
            Map<String, String> headers,
            HttpClientContext context,
            Instant deadline) {
        Duration remaining = Duration.between(clock.instant(), deadline);
        if (remaining.isNegative() || remaining.isZero()) {
            throw timeout(uri, null);
        }
        headers.forEach(request::setHeader);
        ScheduledFuture<?> abort =
                watchdog.schedule(() -> request.cancel(), remaining.toMillis(), TimeUnit.MILLISECONDS);
        try {
            return http.execute(request, context, response -> read(uri, response, maxBytes));
        } catch (SafeHttpException e) {
            throw e;
        } catch (IOException e) {
            throw translate(uri, e, request.isCancelled() || !clock.instant().isBefore(deadline));
        } finally {
            abort.cancel(false);
        }
    }

    private static FetchResponse read(URI uri, ClassicHttpResponse response, long maxBytes) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        for (Header header : response.getHeaders()) {
            headers.putIfAbsent(header.getName().toLowerCase(Locale.ROOT), header.getValue());
        }
        HttpEntity entity = response.getEntity();
        byte[] body = entity == null ? new byte[0] : readLimited(uri, entity, maxBytes);
        return new FetchResponse(uri, response.getCode(), headers, body);
    }

    private static byte[] readLimited(URI uri, HttpEntity entity, long maxBytes) throws IOException {
        if (entity.getContentLength() > maxBytes) {
            throw tooLarge(uri, maxBytes);
        }
        try (InputStream in = entity.getContent()) {
            if (in == null) {
                return new byte[0];
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[BUFFER];
            long total = 0;
            for (int n; (n = in.read(buffer)) != -1; ) {
                total += n;
                if (total > maxBytes) {
                    throw tooLarge(uri, maxBytes);
                }
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    /** Scheme, credentials, port and (early, for a clear error) the addresses the host resolves to. */
    private URI checkUrl(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw notAllowed(uri, "scheme");
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null) {
            throw notAllowed(uri, "host or credentials");
        }
        if (isAmbiguousNumericHost(uri.getHost())) {
            throw notAllowed(uri, "numeric host");
        }
        int port = uri.getPort() == -1 ? (scheme.equals("https") ? 443 : 80) : uri.getPort();
        if (!properties.allowedPorts().contains(port)) {
            throw notAllowed(uri, "port " + port);
        }
        checkedAddresses(uri.getHost());
        return uri;
    }

    /**
     * Hosts like {@code 2130706433}, {@code 0x7f.1} or {@code 0177.0.0.1} mean different addresses to different parsers
     * (browsers read the last one as octal 127.0.0.1, Java as 177.0.0.1). Only plain dotted-decimal IPv4 is accepted.
     */
    private static boolean isAmbiguousNumericHost(String host) {
        if (!NUMERIC_HOST.matcher(host).matches()) {
            return false;
        }
        return !CANONICAL_IPV4.matcher(host).matches();
    }

    private InetAddress[] checkedAddresses(String host) {
        String bare = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(bare);
        } catch (UnknownHostException e) {
            throw new SafeHttpException(SafeHttpException.Reason.UNKNOWN_HOST, "Unknown host " + host, e);
        }
        if (addresses.length == 0) {
            throw new SafeHttpException(SafeHttpException.Reason.UNKNOWN_HOST, "Unknown host " + host);
        }
        for (InetAddress address : addresses) {
            if (!addressAllowed.test(address)) {
                throw new SafeHttpException(
                        SafeHttpException.Reason.URL_NOT_ALLOWED, "Host " + host + " resolves to a blocked address");
            }
        }
        return addresses;
    }

    private static URI resolveLocation(URI current, String location) {
        try {
            return current.resolve(new URI(location.trim()));
        } catch (URISyntaxException | IllegalArgumentException e) {
            throw new SafeHttpException(SafeHttpException.Reason.FAILED, "Invalid redirect location", e);
        }
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static SafeHttpException translate(URI uri, IOException e, boolean deadlinePassed) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof BlockedAddressException) {
                return new SafeHttpException(SafeHttpException.Reason.URL_NOT_ALLOWED, t.getMessage(), e);
            }
            if (t instanceof UnknownHostException) {
                return new SafeHttpException(SafeHttpException.Reason.UNKNOWN_HOST, "Unknown host " + uri, e);
            }
        }
        if (deadlinePassed || e instanceof SocketTimeoutException || e instanceof InterruptedIOException) {
            return timeout(uri, e);
        }
        return new SafeHttpException(SafeHttpException.Reason.FAILED, "Fetch failed: " + uri, e);
    }

    private static SafeHttpException timeout(URI uri, @Nullable Throwable cause) {
        return cause == null
                ? new SafeHttpException(SafeHttpException.Reason.TIMEOUT, "Timed out: " + uri)
                : new SafeHttpException(SafeHttpException.Reason.TIMEOUT, "Timed out: " + uri, cause);
    }

    private static SafeHttpException tooLarge(URI uri, long maxBytes) {
        return new SafeHttpException(
                SafeHttpException.Reason.TOO_LARGE, "Response from " + uri + " exceeds " + maxBytes + " bytes");
    }

    private static SafeHttpException notAllowed(URI uri, String what) {
        return new SafeHttpException(SafeHttpException.Reason.URL_NOT_ALLOWED, "URL not allowed (" + what + ")");
    }

    @Override
    public void close() throws IOException {
        watchdog.shutdownNow();
        http.close();
    }

    /** Thrown inside the connection manager; {@link #translate} turns it into {@code URL_NOT_ALLOWED}. */
    private static final class BlockedAddressException extends UnknownHostException {
        private static final long serialVersionUID = 1L;

        BlockedAddressException(String host) {
            super("Host " + host + " resolves to a blocked address");
        }
    }

    /** Resolves and checks at connect time; the connection uses exactly the returned addresses. */
    private final class CheckingDnsResolver implements DnsResolver {
        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            InetAddress[] addresses;
            try {
                addresses = checkedAddresses(host);
            } catch (SafeHttpException e) {
                if (e.reason() == SafeHttpException.Reason.URL_NOT_ALLOWED) {
                    throw new BlockedAddressException(host);
                }
                throw new UnknownHostException(host);
            }
            return addresses;
        }

        @Override
        public String resolveCanonicalHostname(String host) {
            return host;
        }
    }
}
