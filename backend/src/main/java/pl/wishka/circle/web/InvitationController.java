package pl.wishka.circle.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.circle.application.CircleInvitationService;
import pl.wishka.circle.application.CircleViews.AcceptedInvitation;
import pl.wishka.circle.application.CircleViews.InvitationView;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.common.security.CurrentUserIdArgumentResolver;

/**
 * The invitation link. Viewing is public (the token is the access control); accepting and declining need a logged-in
 * account, any account (D-3).
 */
@RestController
public class InvitationController {

    private final CircleInvitationService invitations;

    public InvitationController(CircleInvitationService invitations) {
        this.invitations = invitations;
    }

    @GetMapping("/api/public/invitations/{token}")
    public InvitationView view(@PathVariable String token) {
        return invitations.view(token, CurrentUserIdArgumentResolver.currentUserIdIfAny());
    }

    @PostMapping("/api/invitations/{token}/accept")
    public AcceptedInvitation accept(@CurrentUserId long userId, @PathVariable String token) {
        return invitations.accept(token, userId);
    }

    /** An invitation to my own confirmed address, opened from a notification (no secret link involved). */
    @GetMapping("/api/invitations/mine/{id}")
    public InvitationView viewMine(@CurrentUserId long userId, @PathVariable long id) {
        return invitations.viewMine(id, userId);
    }

    @PostMapping("/api/invitations/mine/{id}/accept")
    public AcceptedInvitation acceptMine(@CurrentUserId long userId, @PathVariable long id) {
        return invitations.acceptMine(id, userId);
    }

    @PostMapping("/api/invitations/mine/{id}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void declineMine(@CurrentUserId long userId, @PathVariable long id) {
        invitations.declineMine(id, userId);
    }

    @PostMapping("/api/invitations/{token}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void decline(@CurrentUserId long userId, @PathVariable String token) {
        invitations.decline(token, userId);
    }
}
