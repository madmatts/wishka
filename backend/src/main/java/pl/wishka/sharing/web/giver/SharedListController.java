package pl.wishka.sharing.web.giver;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.sharing.application.GiverListService;
import pl.wishka.sharing.application.GiverViews.GiverListView;
import pl.wishka.sharing.application.GiverViews.GiverLists;

/** Other people's lists shared with my circles. My own lists are never here (404). */
@RestController
@RequestMapping("/api/shared/lists")
public class SharedListController {

    private final GiverListService lists;

    public SharedListController(GiverListService lists) {
        this.lists = lists;
    }

    @GetMapping
    public GiverLists list(@CurrentUserId long userId) {
        return lists.list(userId);
    }

    @GetMapping("/{id}")
    public GiverListView get(@CurrentUserId long userId, @PathVariable long id) {
        return lists.get(userId, id);
    }
}
