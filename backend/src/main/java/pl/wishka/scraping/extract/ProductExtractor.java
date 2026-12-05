package pl.wishka.scraping.extract;

import java.net.URI;
import pl.wishka.scraping.api.ScrapedProduct;

/**
 * Reads product data from an already fetched page (CLAUDE.md §6). Fetching, SSRF checks and bot-protection detection
 * happen once, before any extractor runs; extractors only parse.
 *
 * <p>Per-shop extractors exist only where the scraper report justifies them ({@code docs/scraper-report.md}); the
 * {@link GenericExtractor} handles every other page.
 */
public interface ProductExtractor {

    boolean supports(URI url);

    ScrapedProduct extract(FetchedPage page);
}
