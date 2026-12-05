package pl.wishka.scraping.api;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * Product data read from a shop page. Every field may be missing: scraping only pre-fills the form (CLAUDE.md §6).
 *
 * @param imageUrl absolute http(s) URL of the product photo on the shop's server (never shown to users: we download it)
 */
public record ScrapedProduct(
        @Nullable String name,
        @Nullable String description,
        @Nullable BigDecimal price,
        @Nullable String currency,
        @Nullable String imageUrl) {

    public static final ScrapedProduct EMPTY = new ScrapedProduct(null, null, null, null, null);

    public boolean isEmpty() {
        return name == null && description == null && price == null && imageUrl == null;
    }

    /** Has everything the "we found it all" banner promises: name, price and photo. */
    public boolean isComplete() {
        return name != null && price != null && imageUrl != null;
    }

    public ScrapedProduct withImageUrl(@Nullable String newImageUrl) {
        return new ScrapedProduct(name, description, price, currency, newImageUrl);
    }
}
