package pl.wishka.wishlist.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.common.config.AppProperties;
import pl.wishka.common.error.ApiException;
import pl.wishka.common.error.ErrorCode;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.api.OwnerItemResponse;
import pl.wishka.item.api.OwnerItems;
import pl.wishka.user.api.UserAccount;
import pl.wishka.user.api.UserAccounts;
import pl.wishka.wishlist.api.OwnerWishlistDetail;
import pl.wishka.wishlist.api.ShareLink;
import pl.wishka.wishlist.api.SharedCircle;
import pl.wishka.wishlist.api.WishlistAudience;
import pl.wishka.wishlist.api.WishlistItemsAdded;
import pl.wishka.wishlist.domain.Wishlist;
import pl.wishka.wishlist.domain.WishlistDetails;
import pl.wishka.wishlist.domain.WishlistItem;
import pl.wishka.wishlist.domain.WishlistItemRepository;
import pl.wishka.wishlist.domain.WishlistRepository;

/**
 * The owner's lists: create, edit, delete, choose and order items, manage the public link. Every lookup is scoped to
 * the owner. Items are read through the item module's API only.
 *
 * <p>Archived items stay on their lists but are hidden from every list view and count (D-8); restoring an item brings
 * it back on its lists.
 */
@Service
public class WishlistService {

    private static final int SHARE_TOKEN_BYTES = 32;

    private final WishlistRepository wishlists;
    private final WishlistItemRepository entries;
    private final OwnerItems items;
    private final WishlistAudience audience;
    private final UserAccounts users;
    private final WishlistProperties properties;
    private final AppProperties app;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final SecureRandom random = new SecureRandom();

    public WishlistService(
            WishlistRepository wishlists,
            WishlistItemRepository entries,
            OwnerItems items,
            WishlistAudience audience,
            UserAccounts users,
            WishlistProperties properties,
            AppProperties app,
            Clock clock,
            ApplicationEventPublisher events) {
        this.wishlists = wishlists;
        this.entries = entries;
        this.items = items;
        this.audience = audience;
        this.users = users;
        this.properties = properties;
        this.app = app;
        this.clock = clock;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<OwnerWishlistSummary> list(long ownerId) {
        List<Wishlist> lists = wishlists.findByOwnerIdOrderByCreatedAtDescIdDesc(ownerId);
        if (lists.isEmpty()) {
            return List.of();
        }
        Set<Long> active = items.activeItemIds(ownerId);
        Map<Long, List<SharedCircle>> circles = audience.circlesByWishlist(
                ownerId, lists.stream().map(Wishlist::getId).toList());
        Map<Long, Long> counts = entries
                .findByWishlistIdIn(lists.stream().map(Wishlist::getId).toList())
                .stream()
                .filter(entry -> active.contains(entry.getItemId()))
                .collect(Collectors.groupingBy(WishlistItem::getWishlistId, Collectors.counting()));
        return lists.stream()
                .map(list -> summary(
                        list,
                        counts.getOrDefault(list.getId(), 0L).intValue(),
                        circles.getOrDefault(list.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public OwnerWishlistDetail get(long ownerId, long wishlistId) {
        return detail(find(ownerId, wishlistId));
    }

    /** Throws {@code WISHLIST_LIMIT_REACHED} for unverified accounts at the limit (D-6). */
    @Transactional
    public OwnerWishlistDetail create(long ownerId, WishlistDetails details) {
        UserAccount owner = owner(ownerId);
        int max = properties.maxListsUnverified();
        if (!owner.emailVerified() && wishlists.countByOwnerId(ownerId) >= max) {
            throw new ApiException(ErrorCode.WISHLIST_LIMIT_REACHED, Map.of("max", max));
        }
        return detail(wishlists.save(new Wishlist(ownerId, details, now())));
    }

    @Transactional
    public OwnerWishlistDetail update(long ownerId, long wishlistId, WishlistDetails details) {
        Wishlist list = find(ownerId, wishlistId);
        list.update(details, now());
        return detail(list);
    }

    /** Deletes the list and its selection. The items stay in the owner's pool. */
    @Transactional
    public void delete(long ownerId, long wishlistId) {
        Wishlist list = find(ownerId, wishlistId);
        entries.deleteAll(entries.findByWishlistIdOrderByPositionAscIdAsc(list.getId()));
        wishlists.delete(list);
    }

    /**
     * Replaces the visible selection with {@code itemIds}, in that order: missing items are added, visible items not
     * listed are removed. Hidden (archived) items on the list are kept, after the visible ones.
     */
    @Transactional
    public OwnerWishlistDetail setItems(long ownerId, long wishlistId, List<Long> itemIds) {
        Wishlist list = find(ownerId, wishlistId);
        List<Long> wanted = List.copyOf(new LinkedHashSet<>(itemIds));
        List<WishlistItem> current = entries.findByWishlistIdOrderByPositionAscIdAsc(list.getId());

        Set<Long> involved = new HashSet<>(wanted);
        current.forEach(entry -> involved.add(entry.getItemId()));
        Map<Long, ItemStatus> statuses = statuses(ownerId, involved);
        wanted.forEach(itemId -> requireActive(statuses.get(itemId)));

        Map<Long, WishlistItem> byItem =
                current.stream().collect(Collectors.toMap(WishlistItem::getItemId, Function.identity()));
        Instant now = now();
        List<WishlistItem> toSave = new ArrayList<>();
        List<Long> added = new ArrayList<>();
        int position = 0;
        for (Long itemId : wanted) {
            WishlistItem entry = byItem.remove(itemId);
            if (entry == null) {
                entry = new WishlistItem(list.getId(), itemId, position, now);
                added.add(itemId);
            } else {
                entry.moveTo(position);
            }
            toSave.add(entry);
            position++;
        }
        List<WishlistItem> toDelete = new ArrayList<>();
        for (WishlistItem entry : current) {
            if (!byItem.containsKey(entry.getItemId())) {
                continue; // already placed above
            }
            if (statuses.get(entry.getItemId()) == ItemStatus.ACTIVE) {
                toDelete.add(entry);
            } else {
                entry.moveTo(position++);
                toSave.add(entry);
            }
        }
        entries.deleteAll(toDelete);
        entries.saveAll(toSave);
        list.touch(now);
        if (!added.isEmpty()) {
            events.publishEvent(new WishlistItemsAdded(list.getId(), added));
        }
        return detail(list);
    }

    /** Adds an active item at the end of the list. Adding an item that is already there changes nothing. */
    @Transactional
    public OwnerWishlistDetail addItem(long ownerId, long wishlistId, long itemId) {
        Wishlist list = find(ownerId, wishlistId);
        requireActive(statuses(ownerId, List.of(itemId)).get(itemId));
        List<WishlistItem> current = entries.findByWishlistIdOrderByPositionAscIdAsc(list.getId());
        if (current.stream().noneMatch(entry -> entry.getItemId() == itemId)) {
            int position =
                    current.stream().mapToInt(WishlistItem::getPosition).max().orElse(-1) + 1;
            entries.save(new WishlistItem(list.getId(), itemId, position, now()));
            list.touch(now());
            events.publishEvent(new WishlistItemsAdded(list.getId(), List.of(itemId)));
        }
        return detail(list);
    }

    /** Takes an item off the list; the item stays in the owner's pool. Removing an absent item changes nothing. */
    @Transactional
    public OwnerWishlistDetail removeItem(long ownerId, long wishlistId, long itemId) {
        Wishlist list = find(ownerId, wishlistId);
        entries.findByWishlistIdOrderByPositionAscIdAsc(list.getId()).stream()
                .filter(entry -> entry.getItemId() == itemId)
                .findFirst()
                .ifPresent(entry -> {
                    entries.delete(entry);
                    list.touch(now());
                });
        return detail(list);
    }

    /**
     * Creates the public link, or replaces it with a new one (the old link stops working). Needs a confirmed email
     * address: unverified accounts can't share (D-6).
     */
    @Transactional
    public OwnerWishlistDetail createShareLink(long ownerId, long wishlistId) {
        Wishlist list = find(ownerId, wishlistId);
        if (!owner(ownerId).emailVerified()) {
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED);
        }
        list.replaceShareToken(newShareToken(), now());
        return detail(list);
    }

    @Transactional
    public OwnerWishlistDetail revokeShareLink(long ownerId, long wishlistId) {
        Wishlist list = find(ownerId, wishlistId);
        list.revokeShareToken(now());
        return detail(list);
    }

    private OwnerWishlistDetail detail(Wishlist list) {
        List<Long> order = entries.findByWishlistIdOrderByPositionAscIdAsc(list.getId()).stream()
                .map(WishlistItem::getItemId)
                .toList();
        Map<Long, OwnerItemResponse> byId = items.findOwned(list.getOwnerId(), order).stream()
                .collect(Collectors.toMap(OwnerItemResponse::id, Function.identity()));
        List<OwnerItemResponse> visible = order.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .filter(item -> item.status() == ItemStatus.ACTIVE)
                .toList();
        return new OwnerWishlistDetail(
                list.getId(),
                list.getName(),
                list.getOccasion(),
                list.getOccasionLabel(),
                list.getOccasionDate(),
                visible,
                shareLink(list),
                audience.circlesByWishlist(list.getOwnerId(), List.of(list.getId()))
                        .getOrDefault(list.getId(), List.of()),
                list.getCreatedAt(),
                list.getUpdatedAt());
    }

    private OwnerWishlistSummary summary(Wishlist list, int itemCount, List<SharedCircle> sharedWith) {
        return new OwnerWishlistSummary(
                list.getId(),
                list.getName(),
                list.getOccasion(),
                list.getOccasionLabel(),
                list.getOccasionDate(),
                itemCount,
                shareLink(list),
                sharedWith,
                list.getCreatedAt(),
                list.getUpdatedAt());
    }

    private @Nullable ShareLink shareLink(Wishlist list) {
        String token = list.getShareToken();
        Instant createdAt = list.getShareTokenCreatedAt();
        if (token == null || createdAt == null) {
            return null;
        }
        return new ShareLink(token, shareUrl(token), createdAt);
    }

    /** Public list page of the frontend; it reads {@code /api/public/lists/{token}} (sharing module). */
    private String shareUrl(String token) {
        String base = app.baseUrl().toString();
        return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + "/l/" + token;
    }

    private String newShareToken() {
        byte[] bytes = new byte[SHARE_TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private Map<Long, ItemStatus> statuses(long ownerId, Collection<Long> itemIds) {
        return items.findOwned(ownerId, itemIds).stream()
                .collect(Collectors.toMap(OwnerItemResponse::id, OwnerItemResponse::status));
    }

    private static void requireActive(@Nullable ItemStatus status) {
        if (status == null) {
            throw new ApiException(ErrorCode.ITEM_NOT_FOUND);
        }
        if (status != ItemStatus.ACTIVE) {
            throw new ApiException(ErrorCode.ITEM_NOT_ACTIVE);
        }
    }

    private Wishlist find(long ownerId, long wishlistId) {
        return wishlists
                .findByIdAndOwnerId(wishlistId, ownerId)
                .orElseThrow(() -> new ApiException(ErrorCode.WISHLIST_NOT_FOUND));
    }

    private UserAccount owner(long ownerId) {
        return users.findById(ownerId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }

    private Instant now() {
        return clock.instant();
    }
}
