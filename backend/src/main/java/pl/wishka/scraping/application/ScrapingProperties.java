package pl.wishka.scraping.application;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Politeness and caching for product page reads (docs/scraper-report.md, R4 and R5).
 *
 * @param hostInterval minimum gap between two requests to the same shop, across all users
 * @param maxThrottleWait longer queue than this → give up with "unavailable" instead of making the user wait
 * @param cacheTtl how long a result for the same URL is reused
 * @param cacheSize at most this many cached URLs
 * @param blockedHosts shops known to block every automated read: we don't even try (Allegro, D-11)
 */
@ConfigurationProperties(prefix = "app.scraping")
public record ScrapingProperties(
        Duration hostInterval, Duration maxThrottleWait, Duration cacheTtl, int cacheSize, List<String> blockedHosts) {

    public ScrapingProperties {
        blockedHosts = List.copyOf(blockedHosts);
    }
}
