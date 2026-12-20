package pl.wishka.circle.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.circle.application.CircleInvitationService;
import pl.wishka.circle.application.CircleService;
import pl.wishka.circle.application.CircleViews.OwnerCircleDetail;
import pl.wishka.circle.application.CircleViews.OwnerCircleList;
import pl.wishka.common.security.CurrentUserId;

/** The owner's circles, members and invitations. Owner-facing: no reservation data (golden rule 1). */
@RestController
@RequestMapping("/api/me/circles")
public class CircleController {

    private final CircleService circles;
    private final CircleInvitationService invitations;

    public CircleController(CircleService circles, CircleInvitationService invitations) {
        this.circles = circles;
        this.invitations = invitations;
    }

    public record CircleRequest(@NotBlank @Size(max = 60) String name) {

        String trimmedName() {
            return name.strip();
        }
    }

    public record InviteRequest(@NotEmpty @Size(max = 10) List<@NotBlank @Email @Size(max = 254) String> emails) {}

    @GetMapping
    public OwnerCircleList list(@CurrentUserId long userId) {
        return circles.list(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerCircleDetail create(@CurrentUserId long userId, @Valid @RequestBody CircleRequest request) {
        return circles.create(userId, request.trimmedName());
    }

    @GetMapping("/{id}")
    public OwnerCircleDetail get(@CurrentUserId long userId, @PathVariable long id) {
        return circles.get(userId, id);
    }

    @PutMapping("/{id}")
    public OwnerCircleDetail rename(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody CircleRequest request) {
        return circles.rename(userId, id, request.trimmedName());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUserId long userId, @PathVariable long id) {
        circles.delete(userId, id);
    }

    /** Members are part of the circle detail; this is the same view, for clients that only need the members. */
    @GetMapping("/{id}/members")
    public OwnerCircleDetail members(@CurrentUserId long userId, @PathVariable long id) {
        return circles.get(userId, id);
    }

    @DeleteMapping("/{id}/members/{memberId}")
    public OwnerCircleDetail removeMember(
            @CurrentUserId long userId, @PathVariable long id, @PathVariable long memberId) {
        return circles.removeMember(userId, id, memberId);
    }

    @PostMapping("/{id}/invitations")
    public OwnerCircleDetail invite(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody InviteRequest request) {
        return invitations.invite(userId, id, request.emails());
    }

    @DeleteMapping("/{id}/invitations/{invitationId}")
    public OwnerCircleDetail revoke(
            @CurrentUserId long userId, @PathVariable long id, @PathVariable long invitationId) {
        return invitations.revoke(userId, id, invitationId);
    }

    @PostMapping("/{id}/invitations/{invitationId}/resend")
    public OwnerCircleDetail resend(
            @CurrentUserId long userId, @PathVariable long id, @PathVariable long invitationId) {
        return invitations.resend(userId, id, invitationId);
    }
}
