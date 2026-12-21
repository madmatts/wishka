package pl.wishka.circle.application;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import pl.wishka.circle.domain.InvitationStatus;

/** Response records of the circle module. Owner views live under {@code /api/me}, member views under {@code /api/shared}. */
public final class CircleViews {

    private CircleViews() {}

    /** One of my circles in the overview: counts plus the first few member names for the avatar stack. */
    public record OwnerCircleSummary(
            long id,
            String name,
            int memberCount,
            int pendingInvitationCount,
            List<String> memberPreview,
            Instant createdAt) {}

    public record OwnerCircleList(List<OwnerCircleSummary> circles, int max) {}

    /** @param invitedEmail where the invitation went when it differs from the account's email (D-3), else null */
    public record OwnerMember(
            long userId,
            String displayName,
            String email,
            @Nullable String invitedEmail,
            Instant joinedAt) {}

    /**
     * @param status {@code PENDING} or {@code EXPIRED} (declined invitations aren't listed)
     * @param claimedByName who accepted it and still has to confirm their email (D-45), else null
     */
    public record OwnerInvitation(
            long id,
            String email,
            InvitationStatus status,
            Instant expiresAt,
            Instant sentAt,
            @Nullable String claimedByName) {}

    public record OwnerCircleDetail(
            long id,
            String name,
            List<OwnerMember> members,
            List<OwnerInvitation> invitations,
            Instant createdAt,
            Instant updatedAt) {}

    /** A person as fellow members see them: display name only, never their email. */
    public record Person(String displayName) {}

    /** A circle I'm a member of. {@code otherMembers} excludes me and the owner. */
    public record MemberCircleSummary(
            long id, String name, Person owner, List<Person> otherMembers, Instant joinedAt) {}

    public record MemberCircleList(List<MemberCircleSummary> circles) {}

    /** Everyone in a circle I belong to: the owner and the members ({@code you} marks me). */
    public record CircleMembers(long circleId, String name, Person owner, List<MemberPerson> members) {}

    public record MemberPerson(String displayName, boolean you) {}

    /**
     * The invitation landing page: the circle name and who invites (plan, Phase 4).
     *
     * @param invitedEmail the address it went to, only for a logged-in viewer (D-45), else null
     * @param invitedEmailHint the address masked ({@code an***@gmail.com}), always present
     * @param viewer present when someone is logged in: own circle, already a member, or they claimed it (D-45)
     */
    public record InvitationView(
            String circleName,
            String inviterName,
            @Nullable String invitedEmail,
            String invitedEmailHint,
            InvitationStatus status,
            Instant expiresAt,
            @Nullable Viewer viewer) {}

    public record Viewer(boolean ownCircle, boolean alreadyMember, boolean claimedByYou) {}

    /**
     * After accepting: where the new member goes next ("Zobacz listy Anny").
     *
     * @param pendingVerification the account's email isn't confirmed yet: the invitation is claimed and the membership
     *     starts once the email is confirmed (D-45)
     */
    public record AcceptedInvitation(long circleId, String circleName, String ownerName, boolean pendingVerification) {}
}
