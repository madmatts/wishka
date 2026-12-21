package pl.wishka.sharing.web.publicview;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserIdArgumentResolver;
import pl.wishka.sharing.application.LinkView;
import pl.wishka.sharing.application.PublicLinkService;

/** The public link of a list. Open to everyone holding it, read-only (D-45). */
@RestController
public class PublicListController {

    private final PublicLinkService links;

    public PublicListController(PublicLinkService links) {
        this.links = links;
    }

    @GetMapping("/api/public/lists/{token}")
    public LinkView view(@PathVariable String token) {
        return links.view(token, CurrentUserIdArgumentResolver.currentUserIdIfAny());
    }
}
