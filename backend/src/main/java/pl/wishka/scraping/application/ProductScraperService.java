package pl.wishka.scraping.application;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.http.FetchResponse;
import pl.wishka.common.http.SafeHttpClient;
import pl.wishka.common.http.SafeHttpException;
import pl.wishka.scraping.api.ProductScraper;
import pl.wishka.scraping.api.ScrapeResult;
import pl.wishka.scraping.api.ScrapeResult.Outcome;
import pl.wishka.scraping.extract.FetchedPage;
import pl.wishka.scraping.extract.ProductExtractor;

/**
 * Fetch once, detect bot protection, pick the first extractor that supports the URL (per-shop ones are ordered before
 * the generic fallback), cache the result for an hour (docs/scraper-report.md, R3–R5).
 */
@Service
public class ProductScraperService implements ProductScraper {

    private static final Logger log = LoggerFactory.getLogger(ProductScraperService.class);
    private static final long MAX_HTML_BYTES = 2L * 1024 * 1024;
    private static final Pattern CHARSET = Pattern.compile("charset=\"?([\\w.:-]+)", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> HEADERS = Map.of(
            "Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5",
            "Accept-Language", "pl-PL,pl;q=0.9,en;q=0.6");

    private final SafeHttpClient http;
    private final List<ProductExtractor> extractors;
    private final HostThrottle throttle;
    private final ScrapingProperties properties;
    private final Clock clock;
    private final Map<URI, Cached> cache;

    public ProductScraperService(
            SafeHttpClient http,
            List<ProductExtractor> extractors,
            HostThrottle throttle,
            ScrapingProperties properties,
            Clock clock) {
        this.http = http;
        this.extractors = extractors;
        this.throttle = throttle;
        this.properties = properties;
        this.clock = clock;
        this.cache = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<URI, Cached> eldest) {
                return size() > properties.cacheSize();
            }
        };
    }

    @Override
    public ScrapeResult scrape(URI url) {
        URI target = normalize(url);
        if (isKnownBlocked(target)) {
            return ScrapeResult.of(Outcome.BLOCKED);
        }
        ScrapeResult cached = cached(target);
        if (cached != null) {
            return cached;
        }
        if (!throttle.acquire(target.getHost().toLowerCase(Locale.ROOT))) {
            return ScrapeResult.of(Outcome.UNAVAILABLE);
        }
        ScrapeResult result = fetchAndExtract(target);
        if (result.outcome() != Outcome.UNAVAILABLE) {
            remember(target, result);
        }
        return result;
    }

    private ScrapeResult fetchAndExtract(URI url) {
        FetchResponse response;
        try {
            response = http.get(url, MAX_HTML_BYTES, HEADERS);
        } catch (SafeHttpException e) {
            if (e.reason() == SafeHttpException.Reason.URL_NOT_ALLOWED) {
                throw new ApiException(ErrorCode.URL_NOT_ALLOWED);
            }
            log.info("Product page {} not read: {}", url.getHost(), e.reason());
            return ScrapeResult.of(Outcome.UNAVAILABLE);
        }
        String html = decode(response);
        if (BlockDetector.isBlocked(response.status(), html)) {
            log.info("Product page {} blocked by the shop (HTTP {})", url.getHost(), response.status());
            return ScrapeResult.of(Outcome.BLOCKED);
        }
        if (!response.isSuccess()) {
            return ScrapeResult.of(Outcome.UNAVAILABLE);
        }
        Document document = Jsoup.parse(html, response.finalUri().toString());
        FetchedPage page = new FetchedPage(response.finalUri(), document);
        ProductExtractor extractor = extractors.stream()
                .filter(candidate -> candidate.supports(page.url()))
                .findFirst()
                .orElseThrow();
        return ScrapeResult.of(extractor.extract(page));
    }

    /** Charset from the Content-Type header, else the page's own meta tag (Jsoup), else UTF-8. */
    private static String decode(FetchResponse response) {
        Charset charset = null;
        String contentType = response.contentType();
        if (contentType != null) {
            Matcher matcher = CHARSET.matcher(contentType);
            if (matcher.find()) {
                try {
                    charset = Charset.forName(matcher.group(1));
                } catch (RuntimeException unknownCharset) {
                    charset = null;
                }
            }
        }
        if (charset != null) {
            return new String(response.body(), charset);
        }
        try {
            return Jsoup.parse(
                            new ByteArrayInputStream(response.body()),
                            null,
                            response.finalUri().toString())
                    .outerHtml();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (RuntimeException e) {
            return new String(response.body(), StandardCharsets.UTF_8);
        }
    }

    /** Drops the #fragment so the same product shares one cache entry; rejects what isn't an http(s) URL. */
    private static URI normalize(URI url) {
        String scheme = url.getScheme() == null ? "" : url.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || url.getHost() == null) {
            throw new ApiException(ErrorCode.URL_NOT_ALLOWED);
        }
        try {
            return new URI(scheme, url.getRawAuthority(), url.getRawPath(), url.getRawQuery(), null).normalize();
        } catch (URISyntaxException e) {
            return URI.create(url.toString().replaceAll("#.*$", ""));
        }
    }

    private boolean isKnownBlocked(URI url) {
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return properties.blockedHosts().stream().anyMatch(b -> host.equals(b) || host.endsWith("." + b));
    }

    private synchronized @Nullable ScrapeResult cached(URI url) {
        Cached entry = cache.get(url);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt().isBefore(clock.instant())) {
            cache.remove(url);
            return null;
        }
        return entry.result();
    }

    private synchronized void remember(URI url, ScrapeResult result) {
        cache.put(url, new Cached(result, clock.instant().plus(properties.cacheTtl())));
    }

    private record Cached(ScrapeResult result, Instant expiresAt) {}
}
