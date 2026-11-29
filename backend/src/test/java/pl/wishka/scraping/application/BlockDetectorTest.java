package pl.wishka.scraping.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BlockDetectorTest {

    @ParameterizedTest
    @CsvSource({
        "allegro-datadome.html, 403, true",
        "x-kom-cloudflare-403.html, 403, true",
        "mediaexpert-challenge-403.html, 403, true",
        "komputronik-429.html, 429, true",
        // Real product pages contain Cloudflare scripts and the word "captcha"; they must not count as blocked.
        "x-kom-product.html, 200, false",
        "mediaexpert-product.html, 200, false",
        "amazon-product.html, 200, false",
        "rossmann-product.html, 200, false",
        // The same challenge pages served with 200 are still recognised by their markers.
        "x-kom-cloudflare-403.html, 200, true",
        "mediaexpert-challenge-403.html, 200, true",
        "komputronik-429.html, 200, true"
    })
    void recognisesBotProtection(String fixture, int status, boolean blocked) throws IOException {
        assertThat(BlockDetector.isBlocked(status, html(fixture))).isEqualTo(blocked);
    }

    private static String html(String fixture) throws IOException {
        try (InputStream in = BlockDetectorTest.class.getResourceAsStream("/scraping/" + fixture)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
