package pl.wishka.wishlist.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.wishlist.application.OwnerWishlistDetail;
import pl.wishka.wishlist.application.OwnerWishlistSummary;
import pl.wishka.wishlist.application.WishlistService;

/** The owner's lists. Owner-facing: no reservation data anywhere (golden rule 1). */
@RestController
@RequestMapping("/api/me/wishlists")
public class WishlistController {

    private final WishlistService wishlists;

    public WishlistController(WishlistService wishlists) {
        this.wishlists = wishlists;
    }

    public record WishlistListResponse(List<OwnerWishlistSummary> wishlists) {}

    /** The visible items of the list in the wanted order (see {@link WishlistService#setItems}). */
    public record ItemOrderRequest(
            @NotNull @Size(max = 1000) List<@NotNull Long> itemIds) {}

    @GetMapping
    public WishlistListResponse list(@CurrentUserId long userId) {
        return new WishlistListResponse(wishlists.list(userId));
    }

    @GetMapping("/{id}")
    public OwnerWishlistDetail get(@CurrentUserId long userId, @PathVariable long id) {
        return wishlists.get(userId, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerWishlistDetail create(@CurrentUserId long userId, @Valid @RequestBody WishlistRequest request) {
        return wishlists.create(userId, request.toDetails());
    }

    @PutMapping("/{id}")
    public OwnerWishlistDetail update(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody WishlistRequest request) {
        return wishlists.update(userId, id, request.toDetails());
    }

    /** Deletes the list only; its items stay in "My items". */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUserId long userId, @PathVariable long id) {
        wishlists.delete(userId, id);
    }

    @PutMapping("/{id}/items")
    public OwnerWishlistDetail setItems(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody ItemOrderRequest request) {
        return wishlists.setItems(userId, id, request.itemIds());
    }

    @PostMapping("/{id}/items/{itemId}")
    public OwnerWishlistDetail addItem(@CurrentUserId long userId, @PathVariable long id, @PathVariable long itemId) {
        return wishlists.addItem(userId, id, itemId);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public OwnerWishlistDetail removeItem(
            @CurrentUserId long userId, @PathVariable long id, @PathVariable long itemId) {
        return wishlists.removeItem(userId, id, itemId);
    }

    /** Creates the public link, or regenerates it: the previous link stops working. */
    @PostMapping("/{id}/share-link")
    public OwnerWishlistDetail createShareLink(@CurrentUserId long userId, @PathVariable long id) {
        return wishlists.createShareLink(userId, id);
    }

    @DeleteMapping("/{id}/share-link")
    public OwnerWishlistDetail revokeShareLink(@CurrentUserId long userId, @PathVariable long id) {
        return wishlists.revokeShareLink(userId, id);
    }
}
