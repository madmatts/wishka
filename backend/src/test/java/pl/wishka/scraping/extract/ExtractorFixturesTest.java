package pl.wishka.scraping.extract;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import pl.wishka.scraping.api.ScrapedProduct;

/** Extractors against real pages saved by the scraping spike (docs/scraper-report.md). No network. */
class ExtractorFixturesTest {

    private final GenericExtractor generic = new GenericExtractor();
    private final XKomExtractor xkom = new XKomExtractor(generic);
    private final AmazonExtractor amazon = new AmazonExtractor(generic);

    @Test
    void xkomUsesJsonLdAndFixesTheImagePlaceholder() throws IOException {
        URI url = URI.create("https://www.x-kom.pl/p/1179921-procesor-intel-core-i7-intel-core-i7-14700k.html");
        assertThat(xkom.supports(url)).isTrue();

        ScrapedProduct product = xkom.extract(page("x-kom-product.html", url));

        assertThat(product.name()).isEqualTo("Intel Core i7-14700K");
        assertThat(product.price()).isEqualByComparingTo("1399");
        assertThat(product.currency()).isEqualTo("PLN");
        assertThat(product.imageUrl())
                .startsWith("https://cdn.x-kom.pl/i/produkt/product-new-big,produkt,")
                .doesNotContain("SEO");
        // x-kom has no JSON-LD description; its meta description is shop SEO and must not pre-fill the form.
        assertThat(product.description()).isNull();
    }

    @Test
    void rossmannGetsTheBrandIntoTheName() throws IOException {
        URI url = URI.create("https://www.rossmann.pl/Produkt/Wody-perfumowane/x,2140458,13266");

        ScrapedProduct product = generic.extract(page("rossmann-product.html", url));

        assertThat(product.name()).isEqualTo("Banderas, The Icon Elixir, woda perfumowana dla kobiet, 50 ml");
        assertThat(product.price()).isEqualByComparingTo("149.99");
        assertThat(product.currency()).isEqualTo("PLN");
        assertThat(product.imageUrl()).contains("product_7_large"); // og:image, not the JSON-LD "medium" one
    }

    @Test
    void mediaExpertPrefersTheLargeOgImage() throws IOException {
        URI url = URI.create("https://www.mediaexpert.pl/telewizory-i-rtv/sluchawki/x");

        ScrapedProduct product = generic.extract(page("mediaexpert-product.html", url));

        assertThat(product.name()).isEqualTo("Słuchawki nauszne SONY WH-1000XM5 ANC Czarny");
        assertThat(product.price()).isEqualByComparingTo("1099.00");
        assertThat(product.imageUrl()).doesNotContain("150_150");
        assertThat(product.isComplete()).isTrue();
    }

    @Test
    void amazonReadsTheHtml() throws IOException {
        URI url = URI.create("https://www.amazon.pl/dp/B07FNMXFQF");
        assertThat(amazon.supports(url)).isTrue();

        ScrapedProduct product = amazon.extract(page("amazon-product.html", url));

        assertThat(product.name()).isEqualTo("LEGO Technic 42095 Sterowana wyścigówka kaskaderska");
        assertThat(product.price()).isEqualByComparingTo(new BigDecimal("819.00"));
        assertThat(product.currency()).isEqualTo("PLN");
        assertThat(product.imageUrl())
                .startsWith("https://m.media-amazon.com/images/I/")
                .endsWith(".jpg");
        assertThat(product.imageUrl()).doesNotContain("share-icons");
    }

    @Test
    void unavailableAmazonProductHasNoPriceFromRecommendations() throws IOException {
        URI url = URI.create("https://www.amazon.pl/dp/B09QFK4CHT");

        ScrapedProduct product = amazon.extract(page("amazon-unavailable.html", url));

        assertThat(product.name()).startsWith("LEGO Technic Dzwig z chwytakiem 42144");
        assertThat(product.price()).isNull();
        assertThat(product.imageUrl()).isNotNull();
    }

    @Test
    void stripsTheShopFromTitles() {
        assertThat(GenericExtractor.stripShopSuffix(
                        "Kamikaze K1 - Hulajnoga elektryczna - najlepsze ceny, tysiące opinii w x-kom.pl", "xkom"))
                .isEqualTo("Kamikaze K1 - Hulajnoga elektryczna");
        assertThat(GenericExtractor.stripShopSuffix("Puzzle | Drogeria Rossmann.pl", "rossmann"))
                .isEqualTo("Puzzle");
        assertThat(GenericExtractor.stripShopSuffix("Rossmann", "rossmann")).isEqualTo("Rossmann");
    }

    @Test
    void emptyPageGivesNothing() {
        URI url = URI.create("https://shop.example/p/1");
        ScrapedProduct product =
                generic.extract(new FetchedPage(url, Jsoup.parse("<html><body>hi</body></html>", url.toString())));

        assertThat(product.isEmpty()).isTrue();
    }

    @Test
    void ignoresDangerousImageUrls() {
        URI url = URI.create("https://shop.example/p/1");
        String html = """
                <html><head><title>Kubek</title>
                <meta property="og:image" content="javascript:alert(1)">
                <meta property="product:price:amount" content="19.90">
                </head></html>""";

        ScrapedProduct product = generic.extract(new FetchedPage(url, Jsoup.parse(html, url.toString())));

        assertThat(product.name()).isEqualTo("Kubek");
        assertThat(product.price()).isEqualByComparingTo("19.90");
        assertThat(product.imageUrl()).isNull();
    }

    static FetchedPage page(String fixture, URI url) throws IOException {
        try (InputStream in = ExtractorFixturesTest.class.getResourceAsStream("/scraping/" + fixture)) {
            assertThat(in).as(fixture).isNotNull();
            String html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return new FetchedPage(url, Jsoup.parse(html, url.toString()));
        }
    }
}
