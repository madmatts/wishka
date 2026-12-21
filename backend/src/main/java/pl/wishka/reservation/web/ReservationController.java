package pl.wishka.reservation.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.reservation.application.MyReservations;
import pl.wishka.reservation.application.MyReservationsService;
import pl.wishka.reservation.application.ReservationFacade;

/**
 * My own reservations of other people's items. Reserving itself goes through a list the giver can see, see the sharing
 * module. Someone else's or an ended reservation is {@code RESERVATION_NOT_FOUND}.
 */
@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final MyReservationsService myReservations;
    private final ReservationFacade reservations;

    public ReservationController(MyReservationsService myReservations, ReservationFacade reservations) {
        this.myReservations = myReservations;
        this.reservations = reservations;
    }

    public record DueDateRequest(@NotNull LocalDate dueDate) {}

    @GetMapping
    public MyReservations list(@CurrentUserId long userId) {
        return myReservations.list(userId);
    }

    @PostMapping("/{id}/fulfilled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markBought(@CurrentUserId long userId, @PathVariable long id) {
        reservations.markBought(userId, id);
    }

    @PatchMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeDueDate(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody DueDateRequest request) {
        reservations.changeDueDate(userId, id, request.dueDate());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@CurrentUserId long userId, @PathVariable long id) {
        reservations.cancel(userId, id);
    }
}
