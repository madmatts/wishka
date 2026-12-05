package pl.wishka.item.application;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.ratelimit.IpRateLimiter;
import pl.wishka.common.ratelimit.RateLimit;
import pl.wishka.scraping.api.ProductScraper;
import pl.wishka.scraping.api.ScrapeResult;
import pl.wishka.scraping.api.ScrapeResult.Outcome;
import pl.wishka.scraping.api.ScrapedProduct;

/**
 * "Paste a link → preview": reads the shop page and downloads its photo, so the owner gets a pre-filled form (CLAUDE.md
 * §8). Nothing is saved as an item yet; the stored photo is cleaned up if the preview is abandoned.
 */
@Service
public class ItemPreviewService {

    /** Per user: generous for real use, stops anyone from using us as a crawler. */
    static final RateLimit PREVIEWS = new RateLimit("item-preview", 30, java.time.Duration.ofMinutes(10));

    public enum Field {
        NAME,
        PRICE,
        IMAGE,
        DESCRIPTION
    }

    /**
     * @param missing fields the form should mark "fill in"
     */
    public record ItemPreview(
            Outcome outcome,
            String url,
            @Nullable String name,
            @Nullable String description,
            @Nullable BigDecimal price,
            @Nullable String currency,
            @Nullable UUID imageId,
            List<Field> missing) {}

    private final ProductScraper scraper;
    private final ImageService images;
    private final IpRateLimiter limiter;

    public ItemPreviewService(ProductScraper scraper, ImageService images, IpRateLimiter limiter) {
        this.scraper = scraper;
        this.images = images;
        this.limiter = limiter;
    }

    public ItemPreview preview(long ownerId, String rawUrl) {
        URI url = parse(rawUrl);
        if (!limiter.tryConsume(PREVIEWS, "user:" + ownerId)) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
        ScrapeResult result = scraper.scrape(url);
        ScrapedProduct product = result.product();
        UUID imageId = null;
        if (product.imageUrl() != null) {
            Optional<UUID> stored = images.importFromUrl(ownerId, product.imageUrl(), url.toString());
            imageId = stored.orElse(null);
        }
        Outcome outcome = result.outcome();
        if (outcome == Outcome.FOUND && imageId == null) {
            outcome = Outcome.PARTIAL;
        }
        List<Field> missing = new ArrayList<>();
        if (outcome == Outcome.FOUND || outcome == Outcome.PARTIAL) {
            if (product.name() == null) {
                missing.add(Field.NAME);
            }
            if (product.price() == null) {
                missing.add(Field.PRICE);
            }
            if (imageId == null) {
                missing.add(Field.IMAGE);
            }
            if (product.description() == null) {
                missing.add(Field.DESCRIPTION);
            }
        }
        return new ItemPreview(
                outcome,
                url.toString(),
                product.name(),
                product.description(),
                product.price(),
                product.price() == null ? null : product.currency() == null ? "PLN" : product.currency(),
                imageId,
                List.copyOf(missing));
    }

    private static URI parse(String rawUrl) {
        String value = rawUrl == null ? "" : rawUrl.strip();
        if (!value.matches("(?i)https?://\\S+")) {
            throw new ApiException(ErrorCode.URL_NOT_ALLOWED);
        }
        try {
            return new URI(value);
        } catch (URISyntaxException e) {
            try {
                // Users paste links with spaces or Polish letters; let the URI class encode them.
                URI loose = URI.create(value.replace(" ", "%20"));
                return new URI(
                        loose.getScheme(),
                        loose.getUserInfo(),
                        loose.getHost(),
                        loose.getPort(),
                        loose.getPath(),
                        loose.getQuery(),
                        null);
            } catch (IllegalArgumentException | URISyntaxException again) {
                throw new ApiException(ErrorCode.URL_NOT_ALLOWED);
            }
        }
    }
}
