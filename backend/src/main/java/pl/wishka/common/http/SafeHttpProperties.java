package pl.wishka.common.http;

import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits for server-side fetches (CLAUDE.md §6).
 *
 * @param userAgent sent with every request; shops serve less to unknown clients
 * @param totalTimeout budget for the whole fetch including redirects and reading the body
 * @param connectTimeout per connection attempt
 * @param maxRedirects redirects followed before giving up
 * @param allowedPorts ports a URL may use (D-18: 80 and 443 only)
 */
@ConfigurationProperties(prefix = "app.http")
public record SafeHttpProperties(
        String userAgent, Duration totalTimeout, Duration connectTimeout, int maxRedirects, Set<Integer> allowedPorts) {

    public SafeHttpProperties {
        allowedPorts = Set.copyOf(allowedPorts);
    }
}
