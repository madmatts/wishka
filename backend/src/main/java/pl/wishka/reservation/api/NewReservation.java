package pl.wishka.reservation.api;

import java.time.Instant;

/** What the reserver gets back; the id lets them undo it right away. */
public record NewReservation(long id, Instant dueAt) {}
