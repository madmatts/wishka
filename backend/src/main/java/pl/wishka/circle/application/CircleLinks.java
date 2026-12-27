package pl.wishka.circle.application;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import pl.wishka.common.config.AppProperties;

/** Absolute links to the frontend's circle pages, always built from {@code APP_BASE_URL}, and email date formatting. */
@Component
public class CircleLinks {

    /** Dates in emails are shown in Polish time: the product's audience (CLAUDE.md, phase 1). */
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private final AppProperties app;

    public CircleLinks(AppProperties app) {
        this.app = app;
    }

    /** The invitation landing page; the raw token is a path segment ({@code /invite/<token>}, design P4-email-invite). */
    public String invitation(String rawToken) {
        return UriComponentsBuilder.fromUri(app.baseUrl())
                .pathSegment("invite", rawToken)
                .build()
                .toUriString();
    }

    /** In-app page of an invitation for the invited account; unlike the emailed link it holds no secret (D-12). */
    static String invitationPath(long invitationId) {
        return "/invitations/" + invitationId;
    }

    public String circle(long circleId) {
        return UriComponentsBuilder.fromUri(app.baseUrl())
                .pathSegment("circles", Long.toString(circleId))
                .build()
                .toUriString();
    }

    /** {@code 04.12.2026} in Polish, {@code December 4, 2026} in English. */
    static String date(Instant instant, Locale locale) {
        String pattern = "en".equals(locale.getLanguage()) ? "MMMM d, yyyy" : "dd.MM.yyyy";
        return DateTimeFormatter.ofPattern(pattern, locale).withZone(ZONE).format(instant);
    }
}
