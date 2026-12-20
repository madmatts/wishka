package pl.wishka.circle.web;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.circle.application.CircleViews.CircleMembers;
import pl.wishka.circle.application.CircleViews.MemberCircleList;
import pl.wishka.circle.application.MembershipService;
import pl.wishka.common.security.CurrentUserId;

/** Circles I'm a member of. Fellow members are shown by display name only. */
@RestController
@RequestMapping("/api/shared/circles")
public class SharedCircleController {

    private final MembershipService memberships;

    public SharedCircleController(MembershipService memberships) {
        this.memberships = memberships;
    }

    @GetMapping
    public MemberCircleList list(@CurrentUserId long userId) {
        return memberships.list(userId);
    }

    @GetMapping("/{id}/members")
    public CircleMembers members(@CurrentUserId long userId, @PathVariable long id) {
        return memberships.members(userId, id);
    }

    @DeleteMapping("/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@CurrentUserId long userId, @PathVariable long id) {
        memberships.leave(userId, id);
    }
}
