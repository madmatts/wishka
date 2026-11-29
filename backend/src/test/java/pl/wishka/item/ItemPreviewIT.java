package pl.wishka.item;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import pl.wishka.support.AbstractIntegrationTest;
import pl.wishka.support.TestClient;
import pl.wishka.support.TestShop;

/** "Paste a link" end to end against the local {@link TestShop}: scraping, photo download, outcomes, SSRF. */
class ItemPreviewIT extends AbstractIntegrationTest {

    private final TestShop shop = TestShop.get();

    @Test
    void productPageIsPreFilledWithALocallyStoredPhoto() {
        TestClient owner = owner();

        MvcTestResult preview = preview(owner, shop.url("/product?v=1"));

        assertThat(preview)
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.outcome", v -> assertThat(v).isEqualTo("FOUND"))
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Kubek ceramiczny 350 ml"))
                .hasPathSatisfying("$.price", v -> assertThat(v).isEqualTo(49.9))
                .hasPathSatisfying("$.currency", v -> assertThat(v).isEqualTo("PLN"))
                .hasPathSatisfying("$.description", v -> assertThat(v).isEqualTo("Ręcznie malowany."))
                .hasPathSatisfying("$.missing.length()", v -> assertThat(v).isEqualTo(0));
        String imageUrl = JsonPath.read(ItemIT.body(preview), "$.imageUrl");
        assertThat(imageUrl).startsWith("/api/images/").endsWith(".jpg").doesNotContain("shop.test");
        assertThat(client().get(imageUrl)).hasStatus(HttpStatus.OK).hasContentType("image/jpeg");

        String imageId = JsonPath.read(ItemIT.body(preview), "$.imageId");
        assertThat(owner.post("/api/me/items", """
                {"name":"Kubek","priority":"MUST_HAVE","url":"%s","imageId":"%s"}""".formatted(shop.url("/product?v=1"), imageId)))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void sameLinkIsReadFromTheShopOnlyOnce() {
        TestClient owner = owner();
        String url = shop.url("/product?v=cache");
        preview(owner, url);
        int hits = shop.productHits();

        assertThat(preview(owner, url + "#reviews"))
                .bodyJson()
                .hasPathSatisfying("$.outcome", v -> assertThat(v).isEqualTo("FOUND"));
        assertThat(shop.productHits()).isEqualTo(hits);
    }

    @Test
    void pageWithOnlyATitleIsPartial() {
        assertThat(preview(owner(), shop.url("/partial")))
                .bodyJson()
                .hasPathSatisfying("$.outcome", v -> assertThat(v).isEqualTo("PARTIAL"))
                .hasPathSatisfying("$.name", v -> assertThat(v).isEqualTo("Sweter wełniany"))
                .hasPathSatisfying("$.missing", v -> assertThat(v).asList().contains("PRICE", "IMAGE"));
    }

    @Test
    void botProtectionMeansBlocked() {
        assertThat(preview(owner(), shop.url("/blocked")))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.outcome", v -> assertThat(v).isEqualTo("BLOCKED"));
    }

    @Test
    void allegroIsNotEvenTried() {
        assertThat(preview(owner(), "https://allegro.pl/oferta/lego-ideas-21348-14937265522"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.outcome", v -> assertThat(v).isEqualTo("BLOCKED"))
                .hasPathSatisfying("$.url", v -> assertThat(v).asString().startsWith("https://allegro.pl/"));
    }

    @Test
    void unreachableShopIsUnavailable() {
        assertThat(preview(owner(), "https://nonexistent.invalid/p/1"))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .hasPathSatisfying("$.outcome", v -> assertThat(v).isEqualTo("UNAVAILABLE"));
    }

    @Test
    void internalAddressesAreRefused() {
        TestClient owner = owner();
        for (String url : new String[] {
            "http://169.254.169.254/latest/meta-data/",
            "http://10.0.0.1/",
            "http://127.0.0.1:8080/actuator",
            "http://localhost:8080/actuator/health",
            "file:///etc/passwd",
            "ftp://shop.test/",
            "not a url",
            shop.url("/to-internal")
        }) {
            assertThat(preview(owner, url))
                    .as(url)
                    .hasStatus(HttpStatus.BAD_REQUEST)
                    .bodyJson()
                    .hasPathSatisfying("$.code", c -> assertThat(c).isEqualTo("URL_NOT_ALLOWED"));
        }
    }

    @Test
    void errorIsTranslated() {
        TestClient owner = owner().language("en");

        assertThat(preview(owner, "http://10.0.0.1/"))
                .bodyJson()
                .hasPathSatisfying("$.detail", d -> assertThat(d).asString().startsWith("We can't open this link"));
    }

    private TestClient owner() {
        String email = uniqueEmail();
        TestClient owner = client().registered(email, "kot-w-butach-27");
        verifyEmail(email);
        return owner;
    }

    private static MvcTestResult preview(TestClient owner, String url) {
        return owner.post("/api/me/items/preview", "{\"url\":\"%s\"}".formatted(url));
    }
}
