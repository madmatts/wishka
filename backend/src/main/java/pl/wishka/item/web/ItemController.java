package pl.wishka.item.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import pl.wishka.common.security.CurrentUserId;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.api.OwnerItemResponse;
import pl.wishka.item.application.ImageService;
import pl.wishka.item.application.ItemPreviewService;
import pl.wishka.item.application.ItemPreviewService.Field;
import pl.wishka.item.application.ItemPreviewService.ItemPreview;
import pl.wishka.item.application.ItemService;
import pl.wishka.item.application.OwnerItem;
import pl.wishka.scraping.api.ScrapeResult.Outcome;

/** The owner's item pool. Owner-facing: no reservation data anywhere (golden rule 1). */
@RestController
@RequestMapping("/api/me/items")
public class ItemController {

    private final ItemService items;
    private final ItemPreviewService previews;

    public ItemController(ItemService items, ItemPreviewService previews) {
        this.items = items;
        this.previews = previews;
    }

    public record ItemListResponse(List<OwnerItemResponse> items, long activeCount, long archiveCount) {}

    public record PreviewRequest(@NotBlank @Size(max = 2048) String url) {}

    public record PreviewResponse(
            Outcome outcome,
            String url,
            @Nullable String name,
            @Nullable String description,
            @Nullable BigDecimal price,
            @Nullable String currency,
            @Nullable UUID imageId,
            @Nullable String imageUrl,
            List<Field> missing) {

        static PreviewResponse from(ItemPreview p) {
            return new PreviewResponse(
                    p.outcome(),
                    p.url(),
                    p.name(),
                    p.description(),
                    p.price(),
                    p.currency(),
                    p.imageId(),
                    p.imageId() == null ? null : ImageService.publicUrl(p.imageId()),
                    p.missing());
        }
    }

    public record StatusRequest(@NotNull ItemStatus status) {}

    /** {@code view=ACTIVE} (default) or {@code ARCHIVE}: everything bought, received or deleted. */
    @GetMapping
    public ItemListResponse list(
            @CurrentUserId long userId, @RequestParam(defaultValue = "ACTIVE") ItemService.View view) {
        List<OwnerItemResponse> list =
                items.list(userId, view).stream().map(OwnerItem::toResponse).toList();
        ItemService.Counts counts = items.counts(userId);
        return new ItemListResponse(list, counts.active(), counts.archive());
    }

    @GetMapping("/{id}")
    public OwnerItemResponse get(@CurrentUserId long userId, @PathVariable long id) {
        return items.get(userId, id).toResponse();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerItemResponse create(@CurrentUserId long userId, @Valid @RequestBody ItemRequest request) {
        return items.create(userId, request.toDetails()).toResponse();
    }

    @PutMapping("/{id}")
    public OwnerItemResponse update(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody ItemRequest request) {
        return items.update(userId, id, request.toDetails()).toResponse();
    }

    @PatchMapping("/{id}/status")
    public OwnerItemResponse changeStatus(
            @CurrentUserId long userId, @PathVariable long id, @Valid @RequestBody StatusRequest request) {
        return items.changeStatus(userId, id, request.status()).toResponse();
    }

    /** Soft delete: the item moves to the archive as {@code DELETED} and can be restored. */
    @DeleteMapping("/{id}")
    public OwnerItemResponse delete(@CurrentUserId long userId, @PathVariable long id) {
        return items.changeStatus(userId, id, ItemStatus.DELETED).toResponse();
    }

    /** Reads the shop page behind {@code url} and returns pre-filled data. Always 200 unless the URL is refused. */
    @PostMapping("/preview")
    public PreviewResponse preview(@CurrentUserId long userId, @Valid @RequestBody PreviewRequest request) {
        return PreviewResponse.from(previews.preview(userId, request.url()));
    }
}
