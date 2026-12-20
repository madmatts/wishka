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

    /** @param status {@code PENDING} or {@code EXPIRED} (declined invitations aren't listed) */
    public record OwnerInvitation(long id, String email, InvitationStatus status, Instant expiresAt, Instant sentAt) {}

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
     * The invitation landing page. Shows only the circle name and who invites (plan, Phase 4) plus the invited address.
     *
     * @param viewer present when someone is logged in: whether it's their own circle or they're already in it
     */
    public record InvitationView(
            String circleName,
            String inviterName,
            String invitedEmail,
            InvitationStatus status,
            Instant expiresAt,
            @Nullable Viewer viewer) {}

    public record Viewer(boolean ownCircle, boolean alreadyMember) {}

    /** After accepting: where the new member goes next ("Zobacz listy Anny"). */
    public record AcceptedInvitation(long circleId, String circleName, String ownerName) {}
}
