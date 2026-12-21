package pl.wishka.circle.application;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.application.CircleViews.OwnerCircleDetail;
import pl.wishka.circle.application.CircleViews.OwnerCircleList;
import pl.wishka.circle.application.CircleViews.OwnerCircleSummary;
import pl.wishka.circle.application.CircleViews.OwnerInvitation;
import pl.wishka.circle.application.CircleViews.OwnerMember;
import pl.wishka.circle.domain.Circle;
import pl.wishka.circle.domain.CircleMember;
import pl.wishka.circle.domain.CircleMemberRepository;
import pl.wishka.circle.domain.CircleRepository;
import pl.wishka.circle.domain.Invitation;
import pl.wishka.circle.domain.InvitationRepository;
import pl.wishka.circle.domain.InvitationStatus;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

/**
 * The owner's circles: create (max 5), rename, delete, see members and open invitations, remove members. Every lookup
 * is scoped to the owner, so a member of my circle gets 404 on it (CLAUDE.md §1.2).
 */
@Service
public class CircleService {

    /** Raised by the {@code circles_enforce_limit} trigger (V8) when a concurrent insert wins the race. */
    private static final String LIMIT_SQLSTATE = "WK001";

    private static final int MEMBER_PREVIEW = 3;

    private final CircleRepository circles;
    private final CircleMemberRepository members;
    private final InvitationRepository invitations;
    private final UserAccounts users;
    private final Clock clock;

    public CircleService(
            CircleRepository circles,
            CircleMemberRepository members,
            InvitationRepository invitations,
            UserAccounts users,
            Clock clock) {
        this.circles = circles;
        this.members = members;
        this.invitations = invitations;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public OwnerCircleList list(long ownerId) {
        List<Circle> owned = circles.findByOwnerIdOrderByCreatedAtAscIdAsc(ownerId);
        if (owned.isEmpty()) {
            return new OwnerCircleList(List.of(), Circle.MAX_PER_OWNER);
        }
        List<Long> ids = owned.stream().map(Circle::getId).toList();
        Map<Long, List<CircleMember>> membersByCircle = members.findByCircleIdInOrderByJoinedAtAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(CircleMember::getCircleId));
        Map<Long, String> names = displayNames(membersByCircle.values().stream()
                .flatMap(List::stream)
                .map(CircleMember::getUserId)
                .toList());
        Instant now = clock.instant();
        Map<Long, Long> pending = invitations.findByCircleIdInAndStatus(ids, InvitationStatus.PENDING).stream()
                .filter(invitation -> invitation.effectiveStatus(now) == InvitationStatus.PENDING)
                .collect(Collectors.groupingBy(Invitation::getCircleId, Collectors.counting()));
        List<OwnerCircleSummary> summaries = owned.stream()
                .map(circle -> {
                    List<CircleMember> inCircle = membersByCircle.getOrDefault(circle.getId(), List.of());
                    List<String> preview = inCircle.stream()
                            .map(member -> names.get(member.getUserId()))
                            .filter(Objects::nonNull)
                            .limit(MEMBER_PREVIEW)
                            .toList();
                    return new OwnerCircleSummary(
                            circle.getId(),
                            circle.getName(),
                            inCircle.size(),
                            pending.getOrDefault(circle.getId(), 0L).intValue(),
                            preview,
                            circle.getCreatedAt());
                })
                .toList();
        return new OwnerCircleList(summaries, Circle.MAX_PER_OWNER);
    }

    @Transactional(readOnly = true)
    public OwnerCircleDetail get(long ownerId, long circleId) {
        return detail(find(ownerId, circleId));
    }

    /** Throws {@code CIRCLE_LIMIT_REACHED} at 5 circles, also when two requests race for the 6th. */
    @Transactional
    public OwnerCircleDetail create(long ownerId, String name) {
        if (circles.countByOwnerId(ownerId) >= Circle.MAX_PER_OWNER) {
            throw limitReached();
        }
        try {
            return detail(circles.saveAndFlush(new Circle(ownerId, name, clock.instant())));
        } catch (DataAccessException e) {
            if (isLimitViolation(e)) {
                throw limitReached();
            }
            throw e;
        }
    }

    @Transactional
    public OwnerCircleDetail rename(long ownerId, long circleId, String name) {
        Circle circle = find(ownerId, circleId);
        circle.rename(name, clock.instant());
        return detail(circle);
    }

    /**
     * Deletes the circle with its members and invitations (cascade). Members aren't notified (design P4: "Członkowie
     * nie dostaną powiadomienia"). The circle's list shares go with it (D-4,
     * cascade in V10).
     */
    @Transactional
    public void delete(long ownerId, long circleId) {
        circles.delete(find(ownerId, circleId));
    }

    /** Removes a member silently (D-4). Removing someone who isn't a member is "not found". */
    @Transactional
    public OwnerCircleDetail removeMember(long ownerId, long circleId, long userId) {
        Circle circle = find(ownerId, circleId);
        CircleMember member = members.findByCircleIdAndUserId(circle.getId(), userId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        members.delete(member);
        return detail(circle);
    }

    Circle find(long ownerId, long circleId) {
        return circles.findByIdAndOwnerId(circleId, ownerId)
                .orElseThrow(() -> new ApiException(ErrorCode.CIRCLE_NOT_FOUND));
    }

    OwnerCircleDetail detail(Circle circle) {
        List<CircleMember> inCircle = members.findByCircleIdOrderByJoinedAtAscIdAsc(circle.getId());
        Map<Long, UserAccount> accounts =
                users.findAllById(inCircle.stream().map(CircleMember::getUserId).toList()).stream()
                        .collect(Collectors.toMap(UserAccount::id, Function.identity()));
        List<OwnerMember> memberViews = inCircle.stream()
                .filter(member -> accounts.containsKey(member.getUserId()))
                .map(member -> {
                    UserAccount account = accounts.get(member.getUserId());
                    String invited = member.getInvitedEmail();
                    return new OwnerMember(
                            account.id(),
                            account.displayName(),
                            account.email(),
                            invited == null || invited.equalsIgnoreCase(account.email()) ? null : invited,
                            member.getJoinedAt());
                })
                .toList();
        Instant now = clock.instant();
        List<Invitation> open = invitations.findByCircleIdAndStatusInOrderBySentAtDescIdDesc(
                circle.getId(), List.of(InvitationStatus.PENDING, InvitationStatus.EXPIRED));
        Map<Long, String> claimers = displayNames(open.stream()
                .map(Invitation::getClaimedByUserId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        List<OwnerInvitation> invitationViews = open.stream()
                .sorted(Comparator.comparing((Invitation invitation) -> invitation.effectiveStatus(now))
                        .thenComparing(Invitation::getSentAt, Comparator.reverseOrder()))
                .map(invitation -> new OwnerInvitation(
                        invitation.getId(),
                        invitation.getEmail(),
                        invitation.effectiveStatus(now),
                        invitation.getExpiresAt(),
                        invitation.getSentAt(),
                        claimedByName(invitation, claimers, now)))
                .toList();
        return new OwnerCircleDetail(
                circle.getId(),
                circle.getName(),
                memberViews,
                invitationViews,
                circle.getCreatedAt(),
                circle.getUpdatedAt());
    }

    /** Who claimed a still-pending invitation and is about to confirm their email (D-45), else null. */
    private static @Nullable String claimedByName(Invitation invitation, Map<Long, String> claimers, Instant now) {
        Long claimer = invitation.getClaimedByUserId();
        if (claimer == null || invitation.effectiveStatus(now) != InvitationStatus.PENDING) {
            return null;
        }
        return claimers.get(claimer);
    }

    private Map<Long, String> displayNames(List<Long> userIds) {
        return users.findAllById(userIds).stream().collect(Collectors.toMap(UserAccount::id, UserAccount::displayName));
    }

    private static ApiException limitReached() {
        return new ApiException(ErrorCode.CIRCLE_LIMIT_REACHED, Map.of("max", Circle.MAX_PER_OWNER));
    }

    private static boolean isLimitViolation(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && LIMIT_SQLSTATE.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
