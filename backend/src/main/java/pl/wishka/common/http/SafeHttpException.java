package pl.wishka.common.http;

import java.io.Serial;

/** A fetch through {@link SafeHttpClient} that was refused or did not complete. */
public class SafeHttpException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public enum Reason {
        /** Scheme, port, credentials in the URL, or an address that is not public (also after a redirect). */
        URL_NOT_ALLOWED,
        /** The host name does not resolve. */
        UNKNOWN_HOST,
        /** The whole fetch, including redirects, took longer than the total budget. */
        TIMEOUT,
        /** The response body is bigger than allowed. */
        TOO_LARGE,
        TOO_MANY_REDIRECTS,
        /** Connection refused/reset, TLS failure, malformed response and other I/O errors. */
        FAILED
    }

    private final Reason reason;

    public SafeHttpException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public SafeHttpException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
