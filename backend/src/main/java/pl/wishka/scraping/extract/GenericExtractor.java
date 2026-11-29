package pl.wishka.scraping.extract;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import pl.wishka.scraping.api.ScrapedProduct;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Works on any page that follows the standards: JSON-LD {@code schema.org/Product} → OpenGraph → {@code <title>} and
 * meta tags (CLAUDE.md §6). Covers x-kom, Rossmann, Media Expert and Komputronik (docs/scraper-report.md).
 *
 * <ul>
 *   <li><b>Name:</b> JSON-LD {@code name}; when it lacks the brand (Rossmann), a page title that contains both is used,
 *       otherwise "brand name". Fallback: OG title, then {@code <title>}, without the shop's own suffix.
 *   <li><b>Photo:</b> {@code og:image} first (JSON-LD often has a thumbnail), then JSON-LD, then {@code twitter:image}.
 *   <li><b>Price:</b> JSON-LD offer, then OG {@code product:price:*}, then microdata {@code itemprop=price}.
 * </ul>
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class GenericExtractor implements ProductExtractor {

    private static final Pattern TITLE_SEPARATORS = Pattern.compile("\\s+[|\\-–—]\\s+");

    private final JsonMapper json = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_TRAILING_COMMA, JsonReadFeature.ALLOW_UNESCAPED_CONTROL_CHARS)
            .build();

    @Override
    public boolean supports(URI url) {
        return true;
    }

    @Override
    public ScrapedProduct extract(FetchedPage page) {
        Document doc = page.document();
        URI base = page.url();
        String shop = Texts.shopLabel(base);
        JsonLdProduct ld = jsonLdProduct(doc).orElse(JsonLdProduct.NONE);

        String title = stripShopSuffix(Texts.clean(doc.title(), 1000), shop);
        String ogTitle = stripShopSuffix(Texts.clean(meta(doc, "og:title"), 1000), shop);
        String name = name(ld, title, ogTitle);

        String image = Texts.firstNonBlank(
                Texts.absoluteHttpUrl(meta(doc, "og:image"), base),
                Texts.absoluteHttpUrl(ld.image(), base),
                Texts.absoluteHttpUrl(meta(doc, "twitter:image"), base));

        BigDecimal price = null;
        String currency = null;
        Optional<BigDecimal> ldPrice = PriceParser.parse(ld.price());
        if (ldPrice.isPresent()) {
            price = ldPrice.get();
            currency = currencyCode(ld.currency());
        } else {
            Optional<BigDecimal> ogPrice = PriceParser.parse(
                    Texts.firstNonBlank(meta(doc, "product:price:amount"), meta(doc, "og:price:amount")));
            if (ogPrice.isPresent()) {
                price = ogPrice.get();
                currency = currencyCode(
                        Texts.firstNonBlank(meta(doc, "product:price:currency"), meta(doc, "og:price:currency")));
            } else {
                Element micro = doc.selectFirst("[itemprop=price]");
                if (micro != null) {
                    String text = Texts.firstNonBlank(micro.attr("content"), micro.text());
                    price = PriceParser.parse(text).orElse(null);
                    Element microCurrency = doc.selectFirst("[itemprop=priceCurrency]");
                    currency = microCurrency == null
                            ? PriceParser.currencyIn(text)
                            : currencyCode(Texts.firstNonBlank(microCurrency.attr("content"), microCurrency.text()));
                }
            }
        }

        // Meta descriptions are often shop SEO ("… w x-kom.pl > Odbiór za 0 zł"): skip the ones naming the shop.
        String description = Texts.clean(
                Texts.firstNonBlank(
                        ld.description(),
                        unlessAboutShop(meta(doc, "og:description"), shop),
                        unlessAboutShop(meta(doc, "description"), shop)),
                Texts.MAX_DESCRIPTION);

        return new ScrapedProduct(name, description, price, price == null ? null : currency, image);
    }

    private static @Nullable String name(JsonLdProduct ld, @Nullable String title, @Nullable String ogTitle) {
        String ldName = Texts.clean(ld.name(), Texts.MAX_NAME);
        String brand = Texts.clean(ld.brand(), 100);
        if (ldName == null) {
            return Texts.clean(Texts.firstNonBlank(ogTitle, title), Texts.MAX_NAME);
        }
        if (brand == null || containsIgnoringCase(ldName, brand)) {
            return ldName;
        }
        for (String candidate : new String[] {title, ogTitle}) {
            if (candidate != null
                    && containsIgnoringCase(candidate, brand)
                    && containsIgnoringCase(candidate, ldName)) {
                return Texts.clean(candidate, Texts.MAX_NAME);
            }
        }
        return Texts.clean(brand + " " + ldName, Texts.MAX_NAME);
    }

    /** "Kamikaze K1 - Hulajnoga elektryczna - najlepsze ceny… x-kom.pl" → drops the trailing parts naming the shop. */
    static @Nullable String stripShopSuffix(@Nullable String title, String shopLabel) {
        if (title == null || shopLabel.isEmpty()) {
            return title;
        }
        List<String> parts = new ArrayList<>(List.of(TITLE_SEPARATORS.split(title)));
        while (parts.size() > 1 && Texts.letters(parts.getLast()).contains(shopLabel)) {
            parts.removeLast();
        }
        return String.join(" - ", parts);
    }

    private static @Nullable String unlessAboutShop(@Nullable String text, String shopLabel) {
        return text == null || (!shopLabel.isEmpty() && Texts.letters(text).contains(shopLabel)) ? null : text;
    }

    private static boolean containsIgnoringCase(String text, String part) {
        return text.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT));
    }

    static @Nullable String currencyCode(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String code = value.strip().toUpperCase(Locale.ROOT);
        return code.matches("[A-Z]{3}") ? code : PriceParser.currencyIn(value);
    }

    private static @Nullable String meta(Document doc, String name) {
        Element element = doc.selectFirst("meta[property=" + name + "], meta[name=" + name + "]");
        return element == null ? null : element.attr("content");
    }

    // --- JSON-LD ---------------------------------------------------------------------------------------------------

    record JsonLdProduct(
            @Nullable String name,
            @Nullable String description,
            @Nullable String price,
            @Nullable String currency,
            @Nullable String image,
            @Nullable String brand) {
        static final JsonLdProduct NONE = new JsonLdProduct(null, null, null, null, null, null);
    }

    Optional<JsonLdProduct> jsonLdProduct(Document doc) {
        for (Element script : doc.select("script[type=application/ld+json]")) {
            try {
                Optional<JsonNode> product = findProduct(json.readTree(script.data()));
                if (product.isPresent()) {
                    return Optional.of(toProduct(product.get()));
                }
            } catch (RuntimeException malformed) {
                // Shops ship broken JSON-LD now and then; the next block or OpenGraph may still work.
            }
        }
        return Optional.empty();
    }

    private static JsonLdProduct toProduct(JsonNode p) {
        JsonNode offer = p.path("offers");
        if (offer.isArray()) {
            offer = offer.path(0);
        }
        String price = Texts.firstNonBlank(
                text(offer.path("price")),
                text(offer.path("lowPrice")),
                text(offer.path("priceSpecification").path("price")));
        String currency = Texts.firstNonBlank(
                text(offer.path("priceCurrency")),
                text(offer.path("priceSpecification").path("priceCurrency")));
        JsonNode brand = p.path("brand");
        if (brand.isArray()) {
            brand = brand.path(0);
        }
        return new JsonLdProduct(
                text(p.path("name")),
                text(p.path("description")),
                price,
                currency,
                image(p.path("image")),
                brand.isObject() ? text(brand.path("name")) : text(brand));
    }

    private static @Nullable String image(JsonNode image) {
        JsonNode first = image.isArray() ? image.path(0) : image;
        return first.isObject()
                ? Texts.firstNonBlank(text(first.path("url")), text(first.path("contentUrl")))
                : text(first);
    }

    private static Optional<JsonNode> findProduct(JsonNode node) {
        if (node.isArray()) {
            for (JsonNode child : node) {
                Optional<JsonNode> found = findProduct(child);
                if (found.isPresent()) {
                    return found;
                }
            }
            return Optional.empty();
        }
        if (!node.isObject()) {
            return Optional.empty();
        }
        JsonNode type = node.path("@type");
        boolean product = type.isArray()
                ? type.valueStream().anyMatch(t -> isProductType(t.asString("")))
                : isProductType(type.asString(""));
        if (product) {
            return Optional.of(node);
        }
        return node.has("@graph") ? findProduct(node.path("@graph")) : Optional.empty();
    }

    private static boolean isProductType(String type) {
        return type.equals("Product") || type.equals("ProductGroup") || type.endsWith("/Product");
    }

    private static @Nullable String text(JsonNode node) {
        if (!node.isValueNode() || node.isNull()) {
            return null;
        }
        String value = node.asString("");
        return value.isBlank() ? null : value;
    }
}
