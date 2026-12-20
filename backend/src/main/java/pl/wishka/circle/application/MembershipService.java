package pl.wishka.circle.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.application.CircleViews.CircleMembers;
import pl.wishka.circle.application.CircleViews.MemberCircleList;
import pl.wishka.circle.application.CircleViews.MemberCircleSummary;
import pl.wishka.circle.application.CircleViews.MemberPerson;
import pl.wishka.circle.application.CircleViews.Person;
import pl.wishka.circle.domain.Circle;
import pl.wishka.circle.domain.CircleMember;
import pl.wishka.circle.domain.CircleMemberRepository;
import pl.wishka.circle.domain.CircleRepository;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

/**
 * The member's side: circles I'm in, who else is in them (display names only), leaving. Members of the same circle can
 * see each other (CLAUDE.md §2); outsiders get 404.
 */
@Service
public class MembershipService {

    private final CircleRepository circles;
    private final CircleMemberRepository members;
    private final UserAccounts users;

    public MembershipService(CircleRepository circles, CircleMemberRepository members, UserAccounts users) {
        this.circles = circles;
        this.members = members;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public MemberCircleList list(long userId) {
        List<CircleMember> mine = members.findByUserIdOrderByJoinedAtAscIdAsc(userId);
        if (mine.isEmpty()) {
            return new MemberCircleList(List.of());
        }
        Map<Long, Circle> byId = circles
                .findByIdIn(mine.stream().map(CircleMember::getCircleId).toList())
                .stream()
                .collect(Collectors.toMap(Circle::getId, Function.identity()));
        Map<Long, List<CircleMember>> everyone = members.findByCircleIdInOrderByJoinedAtAscIdAsc(byId.keySet()).stream()
                .collect(Collectors.groupingBy(CircleMember::getCircleId));
        Set<Long> people = everyone.values().stream()
                .flatMap(List::stream)
                .map(CircleMember::getUserId)
                .collect(Collectors.toCollection(HashSet::new));
        byId.values().forEach(circle -> people.add(circle.getOwnerId()));
        Map<Long, String> names = names(people);
        List<MemberCircleSummary> result = new ArrayList<>();
        for (CircleMember membership : mine) {
            Circle circle = byId.get(membership.getCircleId());
            if (circle == null || !names.containsKey(circle.getOwnerId())) {
                continue;
            }
            List<Person> others = everyone.getOrDefault(circle.getId(), List.of()).stream()
                    .filter(member -> member.getUserId() != userId)
                    .map(member -> names.get(member.getUserId()))
                    .filter(name -> name != null)
                    .map(Person::new)
                    .toList();
            result.add(new MemberCircleSummary(
                    circle.getId(),
                    circle.getName(),
                    new Person(names.get(circle.getOwnerId())),
                    others,
                    membership.getJoinedAt()));
        }
        return new MemberCircleList(result);
    }

    @Transactional(readOnly = true)
    public CircleMembers members(long userId, long circleId) {
        Circle circle = memberCircle(userId, circleId);
        List<CircleMember> everyone = members.findByCircleIdOrderByJoinedAtAscIdAsc(circle.getId());
        Set<Long> people =
                everyone.stream().map(CircleMember::getUserId).collect(Collectors.toCollection(HashSet::new));
        people.add(circle.getOwnerId());
        Map<Long, String> names = names(people);
        List<MemberPerson> memberViews = everyone.stream()
                .filter(member -> names.containsKey(member.getUserId()))
                .map(member -> new MemberPerson(names.get(member.getUserId()), member.getUserId() == userId))
                .toList();
        return new CircleMembers(
                circle.getId(), circle.getName(), new Person(names.getOrDefault(circle.getOwnerId(), "")), memberViews);
    }

    /** Leaves a circle (D-4). The owner isn't notified; coming back needs a new invitation. */
    @Transactional
    public void leave(long userId, long circleId) {
        CircleMember membership = members.findByCircleIdAndUserId(circleId, userId)
                .orElseThrow(() -> new ApiException(ErrorCode.CIRCLE_NOT_FOUND));
        members.delete(membership);
    }

    private Circle memberCircle(long userId, long circleId) {
        if (!members.existsByCircleIdAndUserId(circleId, userId)) {
            throw new ApiException(ErrorCode.CIRCLE_NOT_FOUND);
        }
        return circles.findById(circleId).orElseThrow(() -> new ApiException(ErrorCode.CIRCLE_NOT_FOUND));
    }

    private Map<Long, String> names(Set<Long> userIds) {
        return users.findAllById(userIds).stream().collect(Collectors.toMap(UserAccount::id, UserAccount::displayName));
    }
}
