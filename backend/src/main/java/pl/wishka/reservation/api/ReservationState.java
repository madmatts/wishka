package pl.wishka.reservation.api;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * An item is reserved. Never says by whom, only whether it was the viewer (D-7).
 *
 * @param dueAt only for the viewer's own reservation that still waits to be bought
 */
public record ReservationState(boolean yours, @Nullable Instant dueAt) {}
