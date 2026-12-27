package pl.wishka.circle.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.api.CircleMembership;
import pl.wishka.circle.api.Circles;
import pl.wishka.circle.api.OwnedCircle;
import pl.wishka.circle.domain.Circle;
import pl.wishka.circle.domain.CircleMember;
import pl.wishka.circle.domain.CircleMemberRepository;
import pl.wishka.circle.domain.CircleRepository;

@Service
@Transactional(readOnly = true)
class CirclesService implements Circles {

    private final CircleRepository circles;
    private final CircleMemberRepository members;

    CirclesService(CircleRepository circles, CircleMemberRepository members) {
        this.circles = circles;
        this.members = members;
    }

    @Override
    public List<OwnedCircle> ownedBy(long ownerId) {
        List<Circle> owned = circles.findByOwnerIdOrderByCreatedAtAscIdAsc(ownerId);
        if (owned.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> counts =
                members
                        .findByCircleIdInOrderByJoinedAtAscIdAsc(
                                owned.stream().map(Circle::getId).toList())
                        .stream()
                        .collect(Collectors.groupingBy(CircleMember::getCircleId, Collectors.counting()));
        return owned.stream()
                .map(circle -> new OwnedCircle(
                        circle.getId(),
                        circle.getName(),
                        counts.getOrDefault(circle.getId(), 0L).intValue()))
                .toList();
    }

    @Override
    public List<CircleMembership> membershipsOf(long userId) {
        List<Long> ids = members.findByUserIdOrderByJoinedAtAscIdAsc(userId).stream()
                .map(CircleMember::getCircleId)
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Circle> byId =
                circles.findByIdIn(ids).stream().collect(Collectors.toMap(Circle::getId, Function.identity()));
        return ids.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(circle -> new CircleMembership(circle.getId(), circle.getName(), circle.getOwnerId()))
                .toList();
    }

    @Override
    public Set<Long> membersOf(Collection<Long> circleIds) {
        return members.findByCircleIdInOrderByJoinedAtAscIdAsc(circleIds).stream()
                .map(CircleMember::getUserId)
                .collect(Collectors.toSet());
    }
}
