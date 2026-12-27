package pl.wishka.notification.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.config.AppProperties;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.notification.push.PushSubscriptions;

/** This browser's push subscription (the standard {@code PushSubscription.toJSON()} shape). */
@RestController
@RequestMapping("/api/push")
public class PushController {

    private final PushSubscriptions subscriptions;
    private final AppProperties app;

    public PushController(PushSubscriptions subscriptions, AppProperties app) {
        this.subscriptions = subscriptions;
        this.app = app;
    }

    /** @param publicKey {@code null} when push isn't configured on this server: don't offer it */
    public record VapidKey(@Nullable String publicKey) {}

    public record Keys(
            @NotBlank @Size(max = 120) String p256dh,
            @NotBlank @Size(max = 40) String auth) {}

    public record SubscriptionRequest(
            @NotBlank @Size(max = 1000) String endpoint,
            @NotNull @Valid Keys keys) {}

    public record UnsubscribeRequest(
            @NotBlank @Size(max = 1000) String endpoint) {}

    @GetMapping("/vapid-public-key")
    public VapidKey vapidPublicKey() {
        return new VapidKey(app.push().enabled() ? app.push().publicKey() : null);
    }

    @PostMapping("/subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void subscribe(
            @CurrentUserId long userId,
            @RequestHeader(name = HttpHeaders.USER_AGENT, required = false) @Nullable String userAgent,
            @Valid @RequestBody SubscriptionRequest request) {
        subscriptions.save(
                userId,
                request.endpoint(),
                request.keys().p256dh(),
                request.keys().auth(),
                userAgent);
    }

    @DeleteMapping("/subscriptions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unsubscribe(@CurrentUserId long userId, @Valid @RequestBody UnsubscribeRequest request) {
        subscriptions.remove(userId, request.endpoint());
    }
}
