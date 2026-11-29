package pl.wishka.scraping.extract;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * Turns shop price texts into amounts: {@code 1399}, {@code "1099.00"}, {@code "1 299,00 zł"} (with a non-breaking
 * space), {@code "1,299.00"}, {@code "3 615,10zł"} → 1299.00 etc.
 *
 * <p>With one kind of separator, a group of exactly three digits after it means thousands ({@code "1.299"} → 1299);
 * otherwise it is the decimal separator. With both kinds, the last one is the decimal separator.
 */
public final class PriceParser {

    private static final Pattern NUMBER = Pattern.compile("\\d[\\d\\s\\u00a0\\u202f.,']*");
    private static final BigDecimal MAX = new BigDecimal("999999999.99");

    private PriceParser() {}

    public static Optional<BigDecimal> parse(@Nullable String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = NUMBER.matcher(text);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String raw = matcher.group().replaceAll("[\\s\\u00a0\\u202f']", "");
        raw = raw.replaceAll("[.,]+$", "");
        String normalized = normalize(raw);
        if (normalized == null) {
            return Optional.empty();
        }
        try {
            BigDecimal amount = new BigDecimal(normalized).setScale(2, RoundingMode.HALF_UP);
            return amount.signum() < 0 || amount.compareTo(MAX) > 0 ? Optional.empty() : Optional.of(amount);
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static @Nullable String normalize(String raw) {
        int lastComma = raw.lastIndexOf(',');
        int lastDot = raw.lastIndexOf('.');
        if (lastComma >= 0 && lastDot >= 0) {
            char decimal = lastComma > lastDot ? ',' : '.';
            char grouping = decimal == ',' ? '.' : ',';
            return raw.replace(String.valueOf(grouping), "").replace(decimal, '.');
        }
        char separator = lastComma >= 0 ? ',' : lastDot >= 0 ? '.' : 0;
        if (separator == 0) {
            return raw;
        }
        String[] parts = raw.split(Pattern.quote(String.valueOf(separator)), -1);
        boolean thousands = parts.length > 2 || parts[parts.length - 1].length() == 3;
        if (thousands) {
            return String.join("", parts);
        }
        return raw.replace(separator, '.');
    }

    /** ISO code for a currency symbol or code found in a price text; {@code null} if none is recognised. */
    public static @Nullable String currencyIn(@Nullable String text) {
        if (text == null) {
            return null;
        }
        String t = text.toLowerCase(Locale.ROOT);
        if (t.contains("zł") || t.contains("pln")) {
            return "PLN";
        }
        if (t.contains("€") || t.contains("eur")) {
            return "EUR";
        }
        if (t.contains("£") || t.contains("gbp")) {
            return "GBP";
        }
        if (t.contains("$") || t.contains("usd")) {
            return "USD";
        }
        return null;
    }
}
