package pl.wishka.scraping.extract;

import java.net.URI;
import java.util.Locale;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import pl.wishka.scraping.api.ScrapedProduct;

/**
 * x-kom pages are standard (JSON-LD + OpenGraph), but their image URLs carry a literal {@code {SEO}} placeholder that
 * the CDN answers with 403. Any slug works in its place (docs/scraper-report.md, finding 3).
 */
@Component
@Order(10)
public class XKomExtractor implements ProductExtractor {

    private final GenericExtractor generic;

    public XKomExtractor(GenericExtractor generic) {
        this.generic = generic;
    }

    @Override
    public boolean supports(URI url) {
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
        return host.equals("x-kom.pl") || host.endsWith(".x-kom.pl");
    }

    @Override
    public ScrapedProduct extract(FetchedPage page) {
        ScrapedProduct product = generic.extract(page);
        String image = product.imageUrl();
        if (image == null) {
            return product;
        }
        return product.withImageUrl(image.replace("{SEO}", "produkt").replace("%7BSEO%7D", "produkt"));
    }
}
