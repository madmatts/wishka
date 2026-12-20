package pl.wishka.circle.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.circle.application.CircleViews.AcceptedInvitation;
import pl.wishka.circle.application.CircleViews.InvitationView;
import pl.wishka.circle.application.CircleViews.OwnerCircleDetail;
import pl.wishka.circle.application.CircleViews.Viewer;
import pl.wishka.circle.domain.Circle;
import pl.wishka.circle.domain.CircleMember;
import pl.wishka.circle.domain.CircleMemberRepository;
import pl.wishka.circle.domain.CircleRepository;
import pl.wishka.circle.domain.Invitation;
import pl.wishka.circle.domain.InvitationRepository;
import pl.wishka.circle.domain.InvitationStatus;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.common.ratelimit.EmailRateLimiter;
import pl.wishka.common.security.TokenHasher;
import pl.wishka.notification.api.NotificationEvent;
import pl.wishka.notification.api.NotificationPublisher;
import pl.wishka.notification.api.NotificationType;
import pl.wishka.notification.api.Recipient;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

/**
 * Invitations to circles: the owner invites addresses, resends and revokes; whoever holds the link accepts or declines
 * with any logged-in account (D-3). The link is a single-use bearer secret valid for 7 days (D-4).
 */
@Service
public class CircleInvitationService {

    private final CircleService circleService;
    private final CircleRepository circles;
    private final CircleMemberRepository members;
    private final InvitationRepository invitations;
    private final UserAccounts users;
    private final NotificationPublisher notifications;
    private final EmailRateLimiter limiter;
    private final CircleLinks links;
    private final Clock clock;

    public CircleInvitationService(
            CircleService circleService,
            CircleRepository circles,
            CircleMemberRepository members,
            InvitationRepository invitations,
            UserAccounts users,
            NotificationPublisher notifications,
            EmailRateLimiter limiter,
            CircleLinks links,
            Clock clock) {
        this.circleService = circleService;
        this.circles = circles;
        this.members = members;
        this.invitations = invitations;
        this.users = users;
        this.notifications = notifications;
        this.limiter = limiter;
        this.links = links;
        this.clock = clock;
    }

    /**
     * Invites each address: a new invitation, or a refreshed one (new link, new 7 days) if the address already has an
     * open invitation. All or nothing: an address that belongs to a member ({@code ALREADY_MEMBER}) or to the owner
     * ({@code CANNOT_JOIN_OWN_CIRCLE}) rejects the whole request. Needs a confirmed email address (D-6).
     */
    @Transactional
    public OwnerCircleDetail invite(long ownerId, long circleId, List<String> emails) {
        Circle circle = circleService.find(ownerId, circleId);
        UserAccount owner = verifiedOwner(ownerId);
        Set<String> addresses = new LinkedHashSet<>();
        emails.forEach(email -> addresses.add(normalize(email)));
        if (addresses.isEmpty() || addresses.size() > CircleLimits.MAX_EMAILS_PER_REQUEST) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        Set<Long> memberIds = Set.copyOf(members.findByCircleIdOrderByJoinedAtAscIdAsc(circle.getId()).stream()
                .map(CircleMember::getUserId)
                .toList());
        for (String address : addresses) {
            if (address.equals(normalize(owner.email()))) {
                throw new ApiException(ErrorCode.CANNOT_JOIN_OWN_CIRCLE, Map.of("email", address));
            }
            boolean member = users.findByEmail(address)
                    .map(account -> memberIds.contains(account.id()))
                    .orElse(false);
            if (member) {
                throw new ApiException(ErrorCode.ALREADY_MEMBER, Map.of("email", address));
            }
        }
        Instant now = clock.instant();
        for (String address : addresses) {
            TokenHasher.Token token = TokenHasher.generate();
            Invitation invitation = invitations
                    .findOpen(circle.getId(), address)
                    .map(open -> {
                        open.renew(token.hash(), now);
                        return open;
                    })
                    .orElseGet(() -> invitations.save(new Invitation(circle.getId(), address, token.hash(), now)));
            send(owner, circle, invitation, token.raw());
        }
        return circleService.detail(circle);
    }

    /** Sends the invitation again with a new link and a fresh 7 days; the old link stops working (D-4). */
    @Transactional
    public OwnerCircleDetail resend(long ownerId, long circleId, long invitationId) {
        Circle circle = circleService.find(ownerId, circleId);
        UserAccount owner = verifiedOwner(ownerId);
        Invitation invitation = openInvitation(circle, invitationId);
        TokenHasher.Token token = TokenHasher.generate();
        invitation.renew(token.hash(), clock.instant());
        send(owner, circle, invitation, token.raw());
        return circleService.detail(circle);
    }

    /** Revokes an open invitation: the row goes, so its link reads as unknown. */
    @Transactional
    public OwnerCircleDetail revoke(long ownerId, long circleId, long invitationId) {
        Circle circle = circleService.find(ownerId, circleId);
        invitations.delete(openInvitation(circle, invitationId));
        return circleService.detail(circle);
    }

    /** The landing page. {@code viewerId} is the logged-in user, if any. Unknown or revoked links: INVITATION_INVALID. */
    @Transactional(readOnly = true)
    public InvitationView view(String rawToken, OptionalLong viewerId) {
        Invitation invitation = invitations
                .findByTokenHash(TokenHasher.hash(rawToken))
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
        Circle circle = circle(invitation);
        String inviterName = users.findById(circle.getOwnerId())
                .map(UserAccount::displayName)
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
        Viewer viewer = null;
        if (viewerId.isPresent()) {
            long userId = viewerId.getAsLong();
            viewer = new Viewer(circle.isOwnedBy(userId), members.existsByCircleIdAndUserId(circle.getId(), userId));
        }
        return new InvitationView(
                circle.getName(),
                inviterName,
                invitation.getEmail(),
                invitation.effectiveStatus(clock.instant()),
                invitation.getExpiresAt(),
                viewer);
    }

    /**
     * Joins the circle with the logged-in account, whatever address the invitation went to (D-3). Needs a confirmed
     * email address (plan: "after verification, auto-return to the accept screen"). Single use: the row is locked, so
     * two parallel accepts can't both succeed. The owner gets the "accepted" email.
     */
    @Transactional
    public AcceptedInvitation accept(String rawToken, long userId) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        Invitation invitation = usable(rawToken);
        Circle circle = circle(invitation);
        if (circle.isOwnedBy(userId)) {
            throw new ApiException(ErrorCode.CANNOT_JOIN_OWN_CIRCLE);
        }
        if (!user.emailVerified()) {
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        if (members.existsByCircleIdAndUserId(circle.getId(), userId)) {
            throw new ApiException(ErrorCode.ALREADY_MEMBER, Map.of("email", user.email()));
        }
        Instant now = clock.instant();
        members.save(new CircleMember(circle.getId(), userId, invitation.getEmail(), now));
        invitation.accept(userId, now);
        notifications.publish(NotificationEvent.of(
                NotificationType.CIRCLE_INVITATION_ACCEPTED,
                Recipient.user(circle.getOwnerId()),
                Map.of(
                        "circleName", circle.getName(),
                        "memberName", user.displayName(),
                        "memberEmail", user.email(),
                        "invitedEmail", invitation.getEmail(),
                        "otherAddress", Boolean.toString(!invitation.getEmail().equalsIgnoreCase(user.email())),
                        "actionUrl", links.circle(circle.getId()))));
        String ownerName = users.findById(circle.getOwnerId())
                .map(UserAccount::displayName)
                .orElse("");
        return new AcceptedInvitation(circle.getId(), circle.getName(), ownerName);
    }

    /** Declines; the link can't be used afterwards. The owner isn't notified. */
    @Transactional
    public void decline(String rawToken, long userId) {
        Invitation invitation = usable(rawToken);
        if (circle(invitation).isOwnedBy(userId)) {
            throw new ApiException(ErrorCode.CANNOT_JOIN_OWN_CIRCLE);
        }
        invitation.decline(clock.instant());
    }

    /** Job: marks pending invitations past their expiry as expired, and deletes stale ones (D-4, privacy §10). */
    @Transactional
    public int expireAndPurge() {
        Instant now = clock.instant();
        int expired = invitations.expirePending(now);
        invitations.deleteStale(now.minus(CircleLimits.STALE_INVITATION_RETENTION));
        return expired;
    }

    private Invitation usable(String rawToken) {
        Invitation invitation = invitations
                .findByTokenHashForUpdate(TokenHasher.hash(rawToken))
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
        return switch (invitation.effectiveStatus(clock.instant())) {
            case PENDING -> invitation;
            case EXPIRED -> throw new ApiException(ErrorCode.INVITATION_EXPIRED);
            case ACCEPTED, DECLINED -> throw new ApiException(ErrorCode.INVITATION_USED);
        };
    }

    private Invitation openInvitation(Circle circle, long invitationId) {
        return invitations
                .findByIdAndCircleId(invitationId, circle.getId())
                .filter(invitation -> invitation.getStatus() != InvitationStatus.ACCEPTED)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private Circle circle(Invitation invitation) {
        return circles.findById(invitation.getCircleId())
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
    }

    private UserAccount verifiedOwner(long ownerId) {
        UserAccount owner = users.findById(ownerId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (!owner.emailVerified()) {
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        return owner;
    }

    /**
     * Queues the invitation email in the invitee's language: their account's locale if the address is registered,
     * otherwise the inviter's (plan, Phase 4). Counts against the owner's daily invitation limit.
     */
    private void send(UserAccount owner, Circle circle, Invitation invitation, String rawToken) {
        if (!limiter.tryAcquire(CircleLimits.INVITATIONS_PER_OWNER, owner.email())) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
        Locale locale = users.findByEmail(invitation.getEmail())
                .map(UserAccount::locale)
                .orElse(owner.locale());
        notifications.publish(NotificationEvent.of(
                NotificationType.CIRCLE_INVITATION_RECEIVED,
                Recipient.email(invitation.getEmail(), locale),
                Map.of(
                        "inviterName", owner.displayName(),
                        "circleName", circle.getName(),
                        "expiresOn", CircleLinks.date(invitation.getExpiresAt(), locale),
                        "actionUrl", links.invitation(rawToken))));
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
