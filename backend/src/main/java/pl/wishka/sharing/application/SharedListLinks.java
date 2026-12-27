package pl.wishka.sharing.application;

import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import pl.wishka.common.config.AppProperties;

/** Absolute links to a list as circle members see it, for notifications. */
@Component
class SharedListLinks {

    private final AppProperties app;

    SharedListLinks(AppProperties app) {
        this.app = app;
    }

    String list(long wishlistId) {
        return UriComponentsBuilder.fromUri(app.baseUrl())
                .pathSegment("shared", "lists", Long.toString(wishlistId))
                .build()
                .toUriString();
    }
}
