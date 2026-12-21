package pl.wishka.item.application;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.item.api.ItemChanged;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.api.ItemStatusChanged;
import pl.wishka.item.domain.Item;
import pl.wishka.item.domain.ItemDetails;
import pl.wishka.item.domain.ItemRepository;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;

/** The owner's item pool: add, edit, change status, archive and restore. Every lookup is scoped to the owner. */
@Service
public class ItemService {

    private static final Set<ItemStatus> ACTIVE = EnumSet.of(ItemStatus.ACTIVE);
    private static final Set<ItemStatus> ARCHIVE = EnumSet.complementOf(EnumSet.of(ItemStatus.ACTIVE));
    private static final Set<ItemStatus> COUNTED_FOR_LIMIT = EnumSet.complementOf(EnumSet.of(ItemStatus.DELETED));

    public enum View {
        ACTIVE,
        ARCHIVE
    }

    public record Counts(long active, long archive) {}

    private final ItemRepository items;
    private final ImageService images;
    private final UserAccounts users;
    private final ItemProperties properties;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ItemService(
            ItemRepository items,
            ImageService images,
            UserAccounts users,
            ItemProperties properties,
            ApplicationEventPublisher events,
            Clock clock) {
        this.items = items;
        this.images = images;
        this.users = users;
        this.properties = properties;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<OwnerItem> list(long ownerId, View view) {
        return items
                .findByOwnerIdAndStatusInOrderByStatusChangedAtDescIdDesc(
                        ownerId, view == View.ACTIVE ? ACTIVE : ARCHIVE)
                .stream()
                .map(OwnerItem::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Counts counts(long ownerId) {
        return new Counts(
                items.countByOwnerIdAndStatusIn(ownerId, ACTIVE), items.countByOwnerIdAndStatusIn(ownerId, ARCHIVE));
    }

    @Transactional(readOnly = true)
    public OwnerItem get(long ownerId, long itemId) {
        return OwnerItem.from(find(ownerId, itemId));
    }

    /** Throws {@code ITEM_LIMIT_REACHED} for unverified accounts at the limit (D-6). */
    @Transactional
    public OwnerItem create(long ownerId, ItemDetails details) {
        checkLimit(ownerId);
        checkImage(ownerId, details);
        Item item = items.save(new Item(ownerId, details, now()));
        return OwnerItem.from(item);
    }

    @Transactional
    public OwnerItem update(long ownerId, long itemId, ItemDetails details) {
        Item item = find(ownerId, itemId);
        if (details.imageId() != null && !details.imageId().equals(item.getImageId())) {
            checkImage(ownerId, details);
        }
        ItemSnapshot before = ItemLookupService.snapshot(item);
        boolean significant = item.update(details, now());
        // Written before anyone reacts to it, see ItemLookup.lockActive.
        items.flush();
        events.publishEvent(new ItemChanged(before, ItemLookupService.snapshot(item), significant));
        return OwnerItem.from(item);
    }

    @Transactional
    public OwnerItem changeStatus(long ownerId, long itemId, ItemStatus status) {
        Item item = find(ownerId, itemId);
        ItemStatus previous = item.changeStatus(status, now());
        if (previous != status) {
            items.flush();
            events.publishEvent(new ItemStatusChanged(item.getId(), ownerId, previous, status));
        }
        return OwnerItem.from(item);
    }

    private Item find(long ownerId, long itemId) {
        return items.findByIdAndOwnerId(itemId, ownerId).orElseThrow(() -> new ApiException(ErrorCode.ITEM_NOT_FOUND));
    }

    private void checkLimit(long ownerId) {
        UserAccount owner = users.findById(ownerId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (owner.emailVerified()) {
            return;
        }
        int max = properties.maxItemsUnverified();
        if (items.countByOwnerIdAndStatusIn(ownerId, COUNTED_FOR_LIMIT) >= max) {
            throw new ApiException(ErrorCode.ITEM_LIMIT_REACHED, Map.of("max", max));
        }
    }

    private void checkImage(long ownerId, ItemDetails details) {
        if (details.imageId() != null && !images.isOwnedBy(details.imageId(), ownerId)) {
            throw new ApiException(ErrorCode.IMAGE_INVALID);
        }
    }

    private Instant now() {
        return clock.instant();
    }
}
