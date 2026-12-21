package pl.wishka.circle.api;

/** A circle someone is a member of, and whose circle it is. */
public record CircleMembership(long circleId, String circleName, long ownerId) {}
