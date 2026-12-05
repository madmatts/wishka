package pl.wishka.common.http;

import java.net.URI;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Result of a fetch. Non-2xx statuses are returned, not thrown, so callers can tell "blocked by the shop" (403) from
 * "not found" (404).
 *
 * @param finalUri the URI after redirects
 * @param headers response headers, names in lower case, first value only
 */
public record FetchResponse(URI finalUri, int status, Map<String, String> headers, byte[] body) {

    public FetchResponse {
        headers = Map.copyOf(headers);
    }

    public boolean isSuccess() {
        return status >= 200 && status < 300;
    }

    public Optional<String> header(String name) {
        return Optional.ofNullable(headers.get(name.toLowerCase(java.util.Locale.ROOT)));
    }

    public @Nullable String contentType() {
        return headers.get("content-type");
    }
}
