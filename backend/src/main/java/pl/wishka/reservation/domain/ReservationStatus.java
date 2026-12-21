package pl.wishka.reservation.domain;

public enum ReservationStatus {
    /** The giver intends to buy it by the due date. */
    CONFIRMED,
    CANCELLED,
    /** The due date passed without any action: the item is free again (D-37). */
    EXPIRED,
    /** Bought. The item stays blocked for others and never expires. */
    FULFILLED
}
