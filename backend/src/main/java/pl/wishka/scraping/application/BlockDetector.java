package pl.wishka.scraping.application;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Recognises bot-protection answers (docs/scraper-report.md): DataDome (Allegro), Cloudflare interstitials (x-kom,
 * Komputronik), JS challenge (Media Expert), Amazon captcha. Only specific markers count: Cloudflare injects its
 * challenge script into ordinary pages too, and "captcha" alone appears in normal product pages.
 */
final class BlockDetector {

    private static final List<Pattern> MARKERS = List.of(
            Pattern.compile("captcha-delivery\\.com", Pattern.CASE_INSENSITIVE),
            Pattern.compile("<title>\\s*(Just a moment|Attention Required)", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Enable JavaScript and cookies to continue"),
            Pattern.compile("opfcaptcha|/errors/validateCaptcha", Pattern.CASE_INSENSITIVE),
            Pattern.compile("bm-verify=", Pattern.CASE_INSENSITIVE));

    private BlockDetector() {}

    static boolean isBlocked(int status, String html) {
        if (status == 401 || status == 403 || status == 429) {
            return true;
        }
        String head = html.length() > 200_000 ? html.substring(0, 200_000) : html;
        return MARKERS.stream().anyMatch(marker -> marker.matcher(head).find());
    }
}
