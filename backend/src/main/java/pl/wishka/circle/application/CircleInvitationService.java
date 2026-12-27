package pl.wishka.circle.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import org.springframework.context.event.EventListener;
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
import pl.wishka.user.api.AccountDeleting;
import pl.wishka.user.api.EmailVerified;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

/**
 * Invitations to circles: the owner invites addresses, resends and revokes; whoever holds the link accepts or declines
 * with any logged-in account (D-3). The link is a single-use bearer secret valid for 7 days (D-4). Membership needs a
 * confirmed email (D-45): unconfirmed accounts claim the invitation and join when they confirm.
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
        return view(
                invitations
                        .findByTokenHash(TokenHasher.hash(rawToken))
                        .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID)),
                viewerId);
    }

    /**
     * The same page opened from a notification. Without the secret link only the invited address may see it: the account
     * must have exactly that email, confirmed. For anyone else the invitation doesn't exist.
     */
    @Transactional(readOnly = true)
    public InvitationView viewMine(long invitationId, long userId) {
        return view(mine(invitations.findById(invitationId), userId), OptionalLong.of(userId));
    }

    private InvitationView view(Invitation invitation, OptionalLong viewerId) {
        Circle circle = circle(invitation);
        String inviterName = users.findById(circle.getOwnerId())
                .map(UserAccount::displayName)
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
        InvitationStatus status = invitation.effectiveStatus(clock.instant());
        Viewer viewer = null;
        if (viewerId.isPresent()) {
            long userId = viewerId.getAsLong();
            viewer = new Viewer(
                    circle.isOwnedBy(userId),
                    members.existsByCircleIdAndUserId(circle.getId(), userId),
                    invitation.isClaimedBy(userId));
            if (status == InvitationStatus.PENDING && invitation.isClaimedByOther(userId)) {
                // Someone else holds it (D-45): to this viewer the link is used.
                status = InvitationStatus.ACCEPTED;
            }
        }
        return new InvitationView(
                circle.getName(),
                inviterName,
                viewerId.isPresent() ? invitation.getEmail() : null,
                maskEmail(invitation.getEmail()),
                status,
                invitation.getExpiresAt(),
                viewer);
    }

    /**
     * Joins the circle with the logged-in account, whatever address the invitation went to (D-3). Only a confirmed
     * email makes a full member (D-45): an unconfirmed account claims the invitation instead (nobody else can use it)
     * and joins automatically once it confirms its email ({@link #onEmailVerified}). Single use: the row is locked, so
     * two parallel accepts can't both succeed. The owner gets the "accepted" email when the membership starts.
     */
    @Transactional
    public AcceptedInvitation accept(String rawToken, long userId) {
        return accept(byToken(rawToken), userId);
    }

    /** {@link #accept(String, long)} from a notification, see {@link #viewMine}. */
    @Transactional
    public AcceptedInvitation acceptMine(long invitationId, long userId) {
        return accept(mine(invitations.findByIdForUpdate(invitationId), userId), userId);
    }

    private AcceptedInvitation accept(Invitation invitation, long userId) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        requireUsable(invitation);
        Circle circle = circle(invitation);
        if (circle.isOwnedBy(userId)) {
            throw new ApiException(ErrorCode.CANNOT_JOIN_OWN_CIRCLE);
        }
        if (invitation.isClaimedByOther(userId)) {
            throw new ApiException(ErrorCode.INVITATION_USED);
        }
        if (members.existsByCircleIdAndUserId(circle.getId(), userId)) {
            throw new ApiException(ErrorCode.ALREADY_MEMBER, Map.of("email", user.email()));
        }
        Instant now = clock.instant();
        String ownerName = ownerName(circle);
        if (!user.emailVerified()) {
            invitation.claim(userId, now);
            return new AcceptedInvitation(circle.getId(), circle.getName(), ownerName, true);
        }
        join(invitation, circle, user, now);
        return new AcceptedInvitation(circle.getId(), circle.getName(), ownerName, false);
    }

    /**
     * D-45: the account's email was just confirmed, in this transaction. Each invitation it claimed that is still valid
     * becomes a membership. A claim doesn't extend the 7 days: expired claims are left to expire.
     */
    @EventListener
    @Transactional
    public void onEmailVerified(EmailVerified event) {
        long userId = event.userId();
        List<Invitation> claims = invitations.findPendingClaimsForUpdate(userId);
        if (claims.isEmpty()) {
            return;
        }
        UserAccount user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        Instant now = clock.instant();
        for (Invitation invitation : claims) {
            if (invitation.effectiveStatus(now) != InvitationStatus.PENDING) {
                continue;
            }
            Circle circle = circles.findById(invitation.getCircleId()).orElse(null);
            if (circle == null || circle.isOwnedBy(userId)) {
                continue;
            }
            if (members.existsByCircleIdAndUserId(circle.getId(), userId)) {
                invitation.accept(userId, now);
                continue;
            }
            join(invitation, circle, user, now);
        }
    }

    /** D-47: other people's circles keep nothing about someone who deletes their account. */
    @EventListener
    @Transactional
    public void onAccountDeleting(AccountDeleting event) {
        invitations.deleteAbout(event.userId(), event.addresses());
        members.forgetInvitedEmails(event.addresses());
    }

    private void join(Invitation invitation, Circle circle, UserAccount user, Instant now) {
        members.save(new CircleMember(circle.getId(), user.id(), invitation.getEmail(), now));
        invitation.accept(user.id(), now);
        notifications.publish(NotificationEvent.of(
                        NotificationType.CIRCLE_INVITATION_ACCEPTED,
                        Recipient.user(circle.getOwnerId()),
                        Map.of(
                                "circleName", circle.getName(),
                                "memberName", user.displayName(),
                                "memberEmail", user.email(),
                                "invitedEmail", invitation.getEmail(),
                                "otherAddress",
                                        Boolean.toString(!invitation.getEmail().equalsIgnoreCase(user.email())),
                                "actionUrl", links.circle(circle.getId())))
                .mentioning(user.id()));
    }

    private String ownerName(Circle circle) {
        return users.findById(circle.getOwnerId()).map(UserAccount::displayName).orElse("");
    }

    /**
     * Declines; the link can't be used afterwards. The owner isn't notified. A claimed invitation can only be declined
     * by the account that claimed it (D-45).
     */
    @Transactional
    public void decline(String rawToken, long userId) {
        decline(byToken(rawToken), userId);
    }

    @Transactional
    public void declineMine(long invitationId, long userId) {
        decline(mine(invitations.findByIdForUpdate(invitationId), userId), userId);
    }

    private void decline(Invitation invitation, long userId) {
        requireUsable(invitation);
        if (circle(invitation).isOwnedBy(userId)) {
            throw new ApiException(ErrorCode.CANNOT_JOIN_OWN_CIRCLE);
        }
        if (invitation.isClaimedByOther(userId)) {
            throw new ApiException(ErrorCode.INVITATION_USED);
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

    private Invitation byToken(String rawToken) {
        return invitations
                .findByTokenHashForUpdate(TokenHasher.hash(rawToken))
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
    }

    private Invitation mine(Optional<Invitation> found, long userId) {
        UserAccount user = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        return found.filter(invitation ->
                        user.emailVerified() && invitation.getEmail().equalsIgnoreCase(user.email()))
                .orElseThrow(() -> new ApiException(ErrorCode.INVITATION_INVALID));
    }

    private void requireUsable(Invitation invitation) {
        switch (invitation.effectiveStatus(clock.instant())) {
            case PENDING -> {}
            case EXPIRED -> throw new ApiException(ErrorCode.INVITATION_EXPIRED);
            case ACCEPTED, DECLINED -> throw new ApiException(ErrorCode.INVITATION_USED);
        }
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
     *
     * <p>An account that confirmed the address also gets it in the app and by push, and its preferences apply. An
     * unconfirmed one doesn't: it may not be the person the invitation is for.
     */
    private void send(UserAccount owner, Circle circle, Invitation invitation, String rawToken) {
        if (!limiter.tryAcquire(CircleLimits.INVITATIONS_PER_OWNER, owner.email())) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
        Optional<UserAccount> account = users.findByEmail(invitation.getEmail());
        Locale locale = account.map(UserAccount::locale).orElse(owner.locale());
        Recipient recipient = account.filter(UserAccount::emailVerified)
                .map(invitee -> Recipient.user(invitee.id()))
                .orElseGet(() -> Recipient.email(invitation.getEmail(), locale));
        notifications.publish(NotificationEvent.of(
                        NotificationType.CIRCLE_INVITATION_RECEIVED,
                        recipient,
                        Map.of(
                                "inviterName",
                                owner.displayName(),
                                "circleName",
                                circle.getName(),
                                "expiresOn",
                                CircleLinks.date(invitation.getExpiresAt(), locale),
                                "actionUrl",
                                links.invitation(rawToken),
                                NotificationEvent.APP_PATH,
                                CircleLinks.invitationPath(invitation.getId())))
                .mentioning(owner.id()));
    }

    /** {@code anna@gmail.com} → {@code an***@gmail.com}: enough to recognise one's own address, not to harvest it. */
    static String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at < 0) {
            return "***";
        }
        String local = email.substring(0, at);
        int visible = local.length() <= 2 ? 1 : 2;
        return local.substring(0, Math.min(visible, local.length())) + "***" + email.substring(at);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
