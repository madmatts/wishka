package pl.wishka.circle.api;

/** One of an owner's circles, with the number of its members (the owner not counted). */
public record OwnedCircle(long id, String name, int memberCount) {}
