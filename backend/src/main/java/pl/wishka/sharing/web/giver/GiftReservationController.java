package pl.wishka.sharing.web.giver;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.reservation.api.NewReservation;
import pl.wishka.sharing.application.GiftReservationService;

/**
 * Reserving someone else's item, through a circle ({@code /api/shared}) or a public link ({@code /api/lists/<token>}).
 * Needs an account with a confirmed email either way (D-45). Changing or cancelling: {@code /api/reservations}.
 */
@RestController
public class GiftReservationController {

    private final GiftReservationService reservations;

    public GiftReservationController(GiftReservationService reservations) {
        this.reservations = reservations;
    }

    /** @param dueDate {@code null} = the default (D-37) */
    public record ReserveRequest(@Nullable LocalDate dueDate) {}

    public record AskRequest(@Nullable @Size(max = 300) String message) {}

    @PostMapping("/api/shared/lists/{listId}/items/{itemId}/reservation")
    @ResponseStatus(HttpStatus.CREATED)
    public NewReservation reserve(
            @CurrentUserId long userId,
            @PathVariable long listId,
            @PathVariable long itemId,
            @RequestBody ReserveRequest request) {
        return reservations.reserve(userId, listId, itemId, request.dueDate());
    }

    @PostMapping("/api/lists/{token}/items/{itemId}/reservation")
    @ResponseStatus(HttpStatus.CREATED)
    public NewReservation reserveByLink(
            @CurrentUserId long userId,
            @PathVariable String token,
            @PathVariable long itemId,
            @RequestBody ReserveRequest request) {
        return reservations.reserveByLink(userId, token, itemId, request.dueDate());
    }

    @PostMapping("/api/shared/lists/{listId}/items/{itemId}/conflict-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void ask(
            @CurrentUserId long userId,
            @PathVariable long listId,
            @PathVariable long itemId,
            @Valid @RequestBody AskRequest request) {
        reservations.askReserver(userId, listId, itemId, request.message());
    }

    @PostMapping("/api/lists/{token}/items/{itemId}/conflict-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void askByLink(
            @CurrentUserId long userId,
            @PathVariable String token,
            @PathVariable long itemId,
            @Valid @RequestBody AskRequest request) {
        reservations.askReserverByLink(userId, token, itemId, request.message());
    }
}
