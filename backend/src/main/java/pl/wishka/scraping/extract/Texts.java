package pl.wishka.scraping.extract;

import java.net.URI;
import java.util.Locale;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;
import org.jspecify.annotations.Nullable;

/** Small text helpers shared by the extractors. */
final class Texts {

    static final int MAX_NAME = 300;
    static final int MAX_DESCRIPTION = 2000;

    private Texts() {}

    /** Decodes HTML entities (Amazon puts {@code &mdash;} into JSON-LD), drops tags, collapses whitespace. */
    static @Nullable String clean(@Nullable String text, int maxLength) {
        if (text == null) {
            return null;
        }
        String value = text.contains("&") ? Parser.unescapeEntities(text, false) : text;
        if (value.contains("<")) {
            value = Jsoup.parse(value).text();
        }
        value = value.replaceAll("[\\s\\u00a0\\u202f]+", " ").strip();
        if (value.isEmpty()) {
            return null;
        }
        return value.length() <= maxLength
                ? value
                : value.substring(0, maxLength - 1).strip() + "…";
    }

    static @Nullable String firstNonBlank(@Nullable String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    /** An absolute http(s) URL, resolved against the page; anything else (data:, javascript:, garbage) is dropped. */
    static @Nullable String absoluteHttpUrl(@Nullable String url, URI base) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI resolved = base.resolve(
                    url.strip().replace(" ", "%20").replace("{", "%7B").replace("}", "%7D"));
            String scheme =
                    resolved.getScheme() == null ? "" : resolved.getScheme().toLowerCase(Locale.ROOT);
            return scheme.equals("http") || scheme.equals("https") ? resolved.toString() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** "x-kom.pl" → "xkom", "www.mediaexpert.pl" → "mediaexpert": the shop's name as it appears in page titles. */
    static String shopLabel(URI url) {
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.ROOT);
        String[] labels = host.split("\\.");
        String label = labels.length >= 2 ? labels[labels.length - 2] : host;
        return letters(label);
    }

    static String letters(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }
}
