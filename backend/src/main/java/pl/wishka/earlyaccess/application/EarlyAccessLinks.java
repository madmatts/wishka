package pl.wishka.earlyaccess.application;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import pl.wishka.common.config.AppProperties;

/** Absolute links in the early-access emails, always built from {@code APP_BASE_URL}. */
@Component
public class EarlyAccessLinks {

    static final String ONE_CLICK_UNSUBSCRIBE_PATH = "/api/public/early-access/unsubscribe/one-click";

    private final AppProperties app;

    public EarlyAccessLinks(AppProperties app) {
        this.app = app;
    }

    public String confirm(String rawToken) {
        return withToken("/early/confirm", rawToken);
    }

    /** The page that unsubscribes and shows "Wypisaliśmy Cię". */
    public String unsubscribe(String rawToken) {
        return withToken("/early/unsubscribe", rawToken);
    }

    /** RFC 8058 target for mail clients' own unsubscribe button ({@code POST}, no page). */
    public String oneClickUnsubscribe(String rawToken) {
        return withToken(ONE_CLICK_UNSUBSCRIBE_PATH, rawToken);
    }

    /** Registration, marked as coming from the invitation (the frontend ignores the marker for now). */
    public String register() {
        return UriComponentsBuilder.fromUri(app.baseUrl())
                .path("/register")
                .queryParam("src", "early")
                .build()
                .toUriString();
    }

    private String withToken(String path, String rawToken) {
        return UriComponentsBuilder.fromUri(app.baseUrl())
                .path(path)
                .queryParam("token", rawToken)
                .build()
                .toUriString();
    }
}
