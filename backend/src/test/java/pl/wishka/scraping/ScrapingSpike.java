package pl.wishka.scraping;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pl.wishka.common.http.FetchResponse;
import pl.wishka.common.http.SafeHttpClient;
import pl.wishka.common.http.SafeHttpException;
import pl.wishka.common.http.SafeHttpProperties;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Phase 2a scraping spike (throwaway). Hits real shops over the network, so it is excluded from every build.
 *
 * <p>Run: {@code ./mvnw test -Dtest=ScrapingSpike -Dtest.excludedGroups=none}. Output: {@code target/spike/report.md}
 * plus the fetched HTML ({@code target/spike/*.html}) to pick extractor fixtures from. Findings are written up in
 * {@code docs/scraper-report.md}.
 */
@Tag("spike")
class ScrapingSpike {

    private static final long MAX_HTML = 2L * 1024 * 1024;
    private static final Path OUT = Path.of("target/spike");

    private static final String CHROME_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Safari/537.36";

    /** Browser-like request headers. */
    private static final Map<String, String> BROWSER = Map.of(
            "User-Agent", CHROME_UA,
            "Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
            "Accept-Language", "pl-PL,pl;q=0.9,en-US;q=0.8,en;q=0.7",
            "Upgrade-Insecure-Requests", "1",
            "Sec-Fetch-Dest", "document",
            "Sec-Fetch-Mode", "navigate",
            "Sec-Fetch-Site", "none",
            "Sec-Fetch-User", "?1");

    /** An honest bot identity, to see which shops tolerate one. */
    private static final Map<String, String> BOT = Map.of(
            "User-Agent", "WishkaBot/0.1 (+https://wishka.pl)",
            "Accept", "text/html",
            "Accept-Language", "pl-PL,pl;q=0.9");

    /** Chrome User-Agent with only the basic headers (no Sec-Fetch-*). */
    private static final Map<String, String> CHROME_PLAIN = Map.of(
            "User-Agent", CHROME_UA,
            "Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language", "pl-PL,pl;q=0.9");

    private static final Map<String, Map<String, String>> PROFILES = new LinkedHashMap<>();

    static {
        PROFILES.put("bot", BOT);
        PROFILES.put("chrome", CHROME_PLAIN);
        PROFILES.put("browser", BROWSER);
    }

    private static final Map<String, List<String>> SHOPS = new LinkedHashMap<>();

    static {
        SHOPS.put(
                "allegro",
                List.of(
                        "https://allegro.pl/oferta/lego-city-60462-remix-helikopter-woz-strazacki-i-lodz-podwodna-17817148175",
                        "https://allegro.pl/oferta/lego-technic-supersamochod-lamborghini-revuelto-42214-17682832997",
                        "https://allegro.pl/kategoria/lego-zestawy-305601",
                        "https://allegro.pl/"));
        SHOPS.put(
                "amazon",
                List.of(
                        "https://www.amazon.pl/LEGO-42144-Technic-D%C5%BAwig-chwytakiem/dp/B09QFK4CHT",
                        "https://www.amazon.pl/LEGO-Technic-42096-Porsche-911/dp/B07FP6QNQ7",
                        "https://www.amazon.pl/LEGO-Technic-Betoniarka-42112-elementy/dp/B0813RY13Q",
                        "https://www.amazon.pl/dp/B09QFK4CHT",
                        "https://www.amazon.pl/dp/B07FNMXFQF",
                        "https://www.amazon.pl/dp/B09QG5S459",
                        "https://www.amazon.pl/dp/B07WHF92J1"));
        SHOPS.put(
                "x-kom",
                List.of(
                        "https://www.x-kom.pl/p/1179921-procesor-intel-core-i7-intel-core-i7-14700k.html",
                        "https://www.x-kom.pl/p/1319021-hulajnoga-elektryczna-kamikaze-k1.html",
                        "https://www.x-kom.pl/p/1522875-laptop-15-16-asus-tuf-gaming-a16-ryzen-7-260-16gb-512-win11-rtx5060-144hz.html",
                        "https://www.x-kom.pl/p/1526939-telewizor-65-samsung-ue65m74h-65-mini-led-4k-60-hz-tizen-tv-hdmi-21.html"));
        SHOPS.put(
                "komputronik",
                List.of(
                        "https://www.komputronik.pl/product/1017918/grand-theft-auto-vi-ps5-.html",
                        "https://www.komputronik.pl/product/1035486/telefon-motorola-signature-27-12-512gb-coal-smoke.html",
                        "https://www.komputronik.pl/product/1038485/pad-do-gier-sony-playstation-5-dualsense-edycja-limitowana-gran-turismo.html",
                        "https://www.komputronik.pl/product/1038665/laptop-apple-macbook-pro-m6-14-2-16gb-1tb-mac-os-gwiezdna-czern.html"));
        SHOPS.put(
                "mediaexpert",
                List.of(
                        "https://www.mediaexpert.pl/telewizory-i-rtv/sluchawki/wszystkie-sluchawki/sluchawki-bluetooth-sony-wh1000xm5b-ce7-anc-nauszne-czarne",
                        "https://www.mediaexpert.pl/telewizory-i-rtv/sluchawki/wszystkie-sluchawki/sony",
                        "https://www.mediaexpert.pl/szukaj-wh1000xm5",
                        "https://www.mediaexpert.pl/"));
        SHOPS.put(
                "rossmann",
                List.of(
                        "https://www.rossmann.pl/Produkt/Mgielki-zapachowe/Isana-mgielka-do-ciala-zapachowa-Fig-Chocolate-200-ml,2149627,13268",
                        "https://www.rossmann.pl/Produkt/Wody-perfumowane/Banderas-The-Icon-Elixir-woda-perfumowana-dla-kobiet-50-ml,2140458,13266",
                        "https://www.rossmann.pl/Produkt/Wody-perfumowane/bugatti-Essenza-DOro-woda-perfumowana-dla-kobiet-60-ml,2140455,13266",
                        "https://www.rossmann.pl/Produkt/Mgielki-zapachowe/OnlyBio-Warm-milk-bath-39C-mgielka-do-wlosow-i-ciala-perfumowana-100-ml,2127648,13268"));
    }

    private static final Map<String, Pattern> BLOCK_MARKERS = new LinkedHashMap<>();

    static {
        BLOCK_MARKERS.put("DataDome", Pattern.compile("captcha-delivery\\.com|datadome", Pattern.CASE_INSENSITIVE));
        BLOCK_MARKERS.put("Akamai", Pattern.compile("bm-verify|_abck|akam/", Pattern.CASE_INSENSITIVE));
        // challenge-platform scripts are also injected into normal pages; only the interstitial titles count
        BLOCK_MARKERS.put(
                "Cloudflare", Pattern.compile("<title>(Just a moment|Attention Required)", Pattern.CASE_INSENSITIVE));
        BLOCK_MARKERS.put("JS challenge", Pattern.compile("Enable JavaScript and cookies to continue"));
        BLOCK_MARKERS.put(
                "Amazon captcha", Pattern.compile("opfcaptcha|validateCaptcha|Robot Check", Pattern.CASE_INSENSITIVE));
        BLOCK_MARKERS.put("captcha", Pattern.compile("captcha", Pattern.CASE_INSENSITIVE));
    }

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void run() throws IOException {
        Files.createDirectories(OUT);
        var properties =
                new SafeHttpProperties(CHROME_UA, Duration.ofSeconds(8), Duration.ofSeconds(4), 3, Set.of(80, 443));
        List<Row> rows = new ArrayList<>();
        try (var client = new SafeHttpClient(properties, Clock.systemUTC())) {
            Set<String> only = Set.of(System.getProperty("spike.shops", String.join(",", SHOPS.keySet()))
                    .split(","));
            for (var shop : SHOPS.entrySet()) {
                if (!only.contains(shop.getKey())) {
                    continue;
                }
                int index = 0;
                for (String url : shop.getValue()) {
                    index++;
                    for (var profile : PROFILES.entrySet()) {
                        rows.add(probe(client, shop.getKey(), index, url, profile.getKey(), profile.getValue()));
                        sleepPolitely();
                    }
                }
            }
        }
        String report = render(rows);
        Files.writeString(OUT.resolve("report.md"), report);
        System.out.println(report);
    }

    private Row probe(
            SafeHttpClient client, String shop, int index, String url, String profile, Map<String, String> headers)
            throws IOException {
        long started = System.nanoTime();
        try {
            FetchResponse response = client.get(URI.create(url), MAX_HTML, headers);
            long millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
            String html = new String(response.body(), StandardCharsets.UTF_8);
            Files.writeString(OUT.resolve("%s-%d-%s.html".formatted(shop, index, profile)), html);
            Row row = analyse(shop, index, url, profile, response, html, millis);
            return row.withImage(probeImage(client, row, headers));
        } catch (SafeHttpException e) {
            long millis = Duration.ofNanos(System.nanoTime() - started).toMillis();
            return Row.error(shop, index, url, profile, e.reason() + ": " + e.getMessage(), millis);
        }
    }

    private Row analyse(
            String shop, int index, String url, String profile, FetchResponse response, String html, long millis) {
        Document doc = Jsoup.parse(html, response.finalUri().toString());
        String blocking = BLOCK_MARKERS.entrySet().stream()
                .filter(e -> e.getValue().matcher(html).find())
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse("");
        Map<String, String> ld = jsonLdProduct(doc);
        Map<String, String> og = new LinkedHashMap<>();
        for (String property : List.of(
                "og:type",
                "og:title",
                "og:image",
                "product:price:amount",
                "product:price:currency",
                "og:price:amount",
                "og:price:currency")) {
            String value = doc.select("meta[property=" + property + "]").attr("content");
            if (!value.isBlank()) {
                og.put(property, value);
            }
        }
        boolean microdataPrice = !doc.select("[itemprop=price]").isEmpty();
        return new Row(
                shop,
                index,
                url,
                profile,
                response.status(),
                millis,
                response.body().length,
                response.finalUri().toString().equals(url)
                        ? ""
                        : response.finalUri().toString(),
                response.header("server").orElse(""),
                blocking,
                doc.title(),
                ld,
                og,
                microdataPrice,
                "",
                "");
    }

    /** Downloads the product image the way the image pipeline will: same client, same identity. */
    private static String probeImage(SafeHttpClient client, Row row, Map<String, String> headers) {
        String image = row.ld().getOrDefault("image", "");
        if (image.isBlank()) {
            image = row.og().getOrDefault("og:image", "");
        }
        if (image.isBlank()) {
            return "";
        }
        Map<String, String> imageHeaders = new LinkedHashMap<>(headers);
        imageHeaders.put("Accept", "image/avif,image/webp,image/png,image/jpeg,*/*;q=0.8");
        imageHeaders.put("Referer", row.url());
        try {
            URI uri = URI.create(image.replace("{SEO}", "x").replace(" ", "%20"));
            FetchResponse response = client.get(uri, 5L * 1024 * 1024, imageHeaders);
            return "%d %s %d KB".formatted(response.status(), response.contentType(), response.body().length / 1024);
        } catch (SafeHttpException | IllegalArgumentException e) {
            return "ERR " + e.getMessage();
        }
    }

    /** First schema.org Product found in any JSON-LD block (also inside @graph and arrays). */
    private Map<String, String> jsonLdProduct(Document doc) {
        for (Element script : doc.select("script[type=application/ld+json]")) {
            try {
                Optional<JsonNode> product = findProduct(json.readTree(script.data()));
                if (product.isPresent()) {
                    JsonNode p = product.get();
                    JsonNode offers = p.path("offers");
                    if (offers.isArray()) {
                        offers = offers.path(0);
                    }
                    Map<String, String> found = new LinkedHashMap<>();
                    found.put("name", text(p.path("name")));
                    found.put("price", firstNonBlank(text(offers.path("price")), text(offers.path("lowPrice"))));
                    found.put("currency", text(offers.path("priceCurrency")));
                    JsonNode image = p.path("image");
                    found.put(
                            "image",
                            image.isArray()
                                    ? text(
                                            image.path(0).isObject()
                                                    ? image.path(0).path("url")
                                                    : image.path(0))
                                    : text(image.isObject() ? image.path("url") : image));
                    found.put(
                            "brand",
                            text(p.path("brand").isObject() ? p.path("brand").path("name") : p.path("brand")));
                    found.put("availability", text(offers.path("availability")));
                    return found;
                }
            } catch (RuntimeException malformed) {
                // shops sometimes ship broken JSON-LD; keep looking
            }
        }
        return Map.of();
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
        boolean isProduct = type.isArray()
                ? type.valueStream().anyMatch(t -> isProductType(t.asString()))
                : isProductType(type.asString(""));
        if (isProduct) {
            return Optional.of(node);
        }
        return node.has("@graph") ? findProduct(node.path("@graph")) : Optional.empty();
    }

    private static boolean isProductType(String type) {
        return type.equals("Product") || type.equals("ProductGroup") || type.endsWith("/Product");
    }

    private static String text(JsonNode node) {
        return node.isValueNode() ? node.asString("") : "";
    }

    private static String firstNonBlank(String a, String b) {
        return a.isBlank() ? b : a;
    }

    private static void sleepPolitely() {
        try {
            Thread.sleep(4000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String render(List<Row> rows) {
        StringBuilder md = new StringBuilder("# Scraping spike raw results\n\n");
        md.append(
                "| shop | # | profile | status | ms | KB | blocking | JSON-LD Product | OG | microdata price | title |\n");
        md.append("|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (Row r : rows) {
            md.append("| %s | %d | %s | %s | %d | %d | %s | %s | %s | %s | %s | %s |\n"
                    .formatted(
                            r.shop(),
                            r.index(),
                            r.profile(),
                            r.error().isEmpty() ? String.valueOf(r.status()) : "ERR",
                            r.millis(),
                            r.bytes() / 1024,
                            r.blocking(),
                            r.ld().isEmpty() ? "-" : "yes",
                            r.og().isEmpty() ? "-" : String.join(",", r.og().keySet()),
                            r.microdataPrice() ? "yes" : "-",
                            r.image(),
                            cell(r.title())));
        }
        md.append("\n## Details\n");
        for (Row r : rows) {
            md.append("\n### %s #%d (%s)\n- URL: %s\n".formatted(r.shop(), r.index(), r.profile(), r.url()));
            if (!r.error().isEmpty()) {
                md.append("- error: ").append(r.error()).append('\n');
                continue;
            }
            md.append("- status %d, %d ms, %d bytes, server `%s`%s\n"
                    .formatted(
                            r.status(),
                            r.millis(),
                            r.bytes(),
                            r.server(),
                            r.finalUrl().isEmpty() ? "" : ", final URL " + r.finalUrl()));
            if (!r.blocking().isEmpty()) {
                md.append("- blocking marker: ").append(r.blocking()).append('\n');
            }
            md.append("- JSON-LD Product: ").append(describe(r.ld())).append('\n');
            md.append("- OpenGraph: ").append(describe(r.og())).append('\n');
        }
        return md.toString();
    }

    private static String describe(Map<String, String> values) {
        if (values.isEmpty()) {
            return "none";
        }
        return values.entrySet().stream()
                .map(e -> e.getKey() + "=`" + abbreviate(e.getValue()) + "`")
                .collect(Collectors.joining(", "));
    }

    private static String abbreviate(String value) {
        String v = value.replace('\n', ' ').replace("|", "/");
        return v.length() > 90 ? v.substring(0, 90) + "…" : v;
    }

    private static String cell(String text) {
        return abbreviate(text.toLowerCase(Locale.ROOT).isBlank() ? "" : text);
    }

    private record Row(
            String shop,
            int index,
            String url,
            String profile,
            int status,
            long millis,
            int bytes,
            String finalUrl,
            String server,
            String blocking,
            String title,
            Map<String, String> ld,
            Map<String, String> og,
            boolean microdataPrice,
            String error,
            String image) {

        Row withImage(String imageResult) {
            return new Row(
                    shop,
                    index,
                    url,
                    profile,
                    status,
                    millis,
                    bytes,
                    finalUrl,
                    server,
                    blocking,
                    title,
                    ld,
                    og,
                    microdataPrice,
                    error,
                    imageResult);
        }

        static Row error(String shop, int index, String url, String profile, String error, long millis) {
            return new Row(
                    shop, index, url, profile, 0, millis, 0, "", "", "", "", Map.of(), Map.of(), false, error, "");
        }
    }
}
