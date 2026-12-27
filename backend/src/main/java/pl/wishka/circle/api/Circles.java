package pl.wishka.circle.api;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/** The circle module's API for other modules (sharing). */
public interface Circles {

    /** The owner's circles, oldest first. */
    List<OwnedCircle> ownedBy(long ownerId);

    /** Circles the user is a member of, in the order they joined. Their own circles aren't included. */
    List<CircleMembership> membershipsOf(long userId);

    /** Everyone who belongs to at least one of the circles, once each; owners aren't members. */
    Set<Long> membersOf(Collection<Long> circleIds);
}
