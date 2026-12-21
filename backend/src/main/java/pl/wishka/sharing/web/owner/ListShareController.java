package pl.wishka.sharing.web.owner;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.sharing.application.ListShareService;
import pl.wishka.sharing.application.OwnerListShares;

/** Which circles see my list. Owner-facing: no reservation data anywhere (golden rule 1). */
@RestController
@RequestMapping("/api/me/wishlists/{id}/shares")
public class ListShareController {

    private final ListShareService shares;

    public ListShareController(ListShareService shares) {
        this.shares = shares;
    }

    /** Every circle that should see the list; the others lose access. */
    public record SharesRequest(@NotNull @Size(max = 100) List<@NotNull Long> circleIds) {}

    @GetMapping
    public OwnerListShares get(@CurrentUserId long userId, @PathVariable long id) {
        return shares.get(userId, id);
    }

    @PutMapping
    public OwnerListShares set(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody SharesRequest request) {
        return shares.set(userId, id, request.circleIds());
    }
}
