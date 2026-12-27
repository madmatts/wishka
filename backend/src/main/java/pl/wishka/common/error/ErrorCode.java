package pl.wishka.common.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * Machine-readable error codes returned in every Problem Details response as the {@code code} property. The frontend
 * translates them ({@code errors.<CODE>}). The backend also resolves {@code error.<CODE>} for the localized
 * {@code detail}.
 *
 * <p>Every code must have a message in both {@code messages_pl} and {@code messages_en} (enforced by a test).
 */
public enum ErrorCode {
    BAD_REQUEST(HttpStatus.BAD_REQUEST),
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    CSRF_INVALID(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED),
    CONFLICT(HttpStatus.CONFLICT),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    PAYLOAD_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS),
    INTERNAL(HttpStatus.INTERNAL_SERVER_ERROR),

    // Accounts and login (Phase 1)
    EMAIL_TAKEN(HttpStatus.CONFLICT),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED),
    TOKEN_INVALID_OR_EXPIRED(HttpStatus.BAD_REQUEST),
    EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN),
    CURRENT_PASSWORD_INVALID(HttpStatus.BAD_REQUEST),
    /** The action needs a password or Google login from the last few minutes. */
    REAUTHENTICATION_REQUIRED(HttpStatus.FORBIDDEN),
    LAST_LOGIN_METHOD(HttpStatus.CONFLICT),
    PROVIDER_ALREADY_LINKED(HttpStatus.CONFLICT),

    // Items, images, scraping (Phase 2)
    ITEM_NOT_FOUND(HttpStatus.NOT_FOUND),
    ITEM_LIMIT_REACHED(HttpStatus.FORBIDDEN),
    URL_NOT_ALLOWED(HttpStatus.BAD_REQUEST),
    IMAGE_INVALID(HttpStatus.BAD_REQUEST),
    IMAGE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE),
    ITEM_NOT_ACTIVE(HttpStatus.CONFLICT),

    // Wishlists (Phase 3)
    WISHLIST_NOT_FOUND(HttpStatus.NOT_FOUND),
    WISHLIST_LIMIT_REACHED(HttpStatus.FORBIDDEN),

    // Circles and invitations (Phase 4)
    CIRCLE_NOT_FOUND(HttpStatus.NOT_FOUND),
    CIRCLE_LIMIT_REACHED(HttpStatus.FORBIDDEN),
    ALREADY_MEMBER(HttpStatus.CONFLICT),
    CANNOT_JOIN_OWN_CIRCLE(HttpStatus.CONFLICT),
    INVITATION_INVALID(HttpStatus.NOT_FOUND),
    INVITATION_EXPIRED(HttpStatus.GONE),
    INVITATION_USED(HttpStatus.CONFLICT),

    // Reservations (Phase 6); only givers ever get these
    RESERVATION_TAKEN(HttpStatus.CONFLICT),
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND),
    ITEM_NOT_RESERVED(HttpStatus.CONFLICT),

    // Public forms (Phase 3b)
    CAPTCHA_FAILED(HttpStatus.BAD_REQUEST);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public String messageKey() {
        return "error." + name();
    }

    /** Generic code for framework-raised errors that carry only an HTTP status. */
    public static ErrorCode fromStatus(HttpStatusCode status) {
        return switch (status.value()) {
            case 401 -> UNAUTHORIZED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 409 -> CONFLICT;
            case 413 -> PAYLOAD_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 429 -> TOO_MANY_REQUESTS;
            default -> status.is4xxClientError() ? BAD_REQUEST : INTERNAL;
        };
    }
}
