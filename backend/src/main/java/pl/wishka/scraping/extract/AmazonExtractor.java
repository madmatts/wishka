package pl.wishka.scraping.extract;

import java.math.BigDecimal;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import pl.wishka.scraping.api.ScrapedProduct;

/**
 * Amazon pages carry only the name in JSON-LD and a generic "Amazon" logo in OpenGraph, so the data comes from the HTML
 * (docs/scraper-report.md, finding 4).
 *
 * <p>The price is read <b>only</b> from the core price block. Unavailable products have no buy box, and every other
 * price on the page belongs to recommended products: such items get a name and photo without a price.
 */
@Component
@Order(10)
public class AmazonExtractor implements ProductExtractor {

    private static final String CORE_PRICE = "#corePrice_feature_div, #corePriceDisplay_desktop_feature_div,"
            + " #corePrice_desktop, #apex_desktop_newAccordionRow";

    private static final Map<String, String> CURRENCY_BY_TLD = Map.of(
            "pl", "PLN", "de", "EUR", "fr", "EUR", "it", "EUR", "es", "EUR", "nl", "EUR", "com", "USD", "uk", "GBP");

    private final GenericExtractor generic;

    public AmazonExtractor(GenericExtractor generic) {
        this.generic = generic;
    }

    @Override
    public boolean supports(URI url) {
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
        return host.matches("(.+\\.)?amazon\\.[a-z.]+");
    }

    @Override
    public ScrapedProduct extract(FetchedPage page) {
        Document doc = page.document();
        ScrapedProduct fallback = generic.extract(page);

        Element title = doc.selectFirst("#productTitle");
        String name =
                Texts.firstNonBlank(title == null ? null : Texts.clean(title.text(), Texts.MAX_NAME), fallback.name());

        BigDecimal price = null;
        String currency = null;
        Optional<String> priceText = corePriceText(doc);
        if (priceText.isPresent()) {
            price = PriceParser.parse(priceText.get()).orElse(null);
            currency = Texts.firstNonBlank(PriceParser.currencyIn(priceText.get()), currencyForHost(page.url()));
        }

        String image = Texts.firstNonBlank(
                Texts.absoluteHttpUrl(attr(doc, "img[data-old-hires]", "data-old-hires"), page.url()),
                Texts.absoluteHttpUrl(attr(doc, "#landingImage", "src"), page.url()));

        String bullets = doc.select("#feature-bullets li").stream()
                .map(li -> Texts.clean(li.text(), 400))
                .filter(text -> text != null && !text.isBlank())
                .limit(3)
                .collect(Collectors.joining("\n"));

        return new ScrapedProduct(
                name, bullets.isBlank() ? null : bullets, price, price == null ? null : currency, image);
    }

    private static Optional<String> corePriceText(Document doc) {
        for (Element block : doc.select(CORE_PRICE)) {
            Element offscreen = block.selectFirst(".a-price .a-offscreen");
            if (offscreen != null
                    && PriceParser.parse(offscreen.text()).isPresent()
                    && offscreen.text().matches(".*[.,]\\d{2}.*")) {
                return Optional.of(offscreen.text());
            }
            Element whole = block.selectFirst(".a-price-whole");
            if (whole != null) {
                Element fraction = block.selectFirst(".a-price-fraction");
                Element symbol = block.selectFirst(".a-price-symbol");
                String text = whole.text().replaceAll("[.,]$", "") + "," + (fraction == null ? "00" : fraction.text())
                        + " " + (symbol == null ? "" : symbol.text());
                return Optional.of(text);
            }
        }
        return Optional.empty();
    }

    private static @Nullable String currencyForHost(URI url) {
        String host = url.getHost().toLowerCase(Locale.ROOT);
        return CURRENCY_BY_TLD.get(host.substring(host.lastIndexOf('.') + 1));
    }

    private static @Nullable String attr(Document doc, String selector, String attribute) {
        Element element = doc.selectFirst(selector);
        return element == null ? null : element.attr(attribute);
    }
}
