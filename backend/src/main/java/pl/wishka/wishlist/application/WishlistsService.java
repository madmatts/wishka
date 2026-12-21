package pl.wishka.wishlist.application;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.wishlist.api.OwnerWishlistDetail;
import pl.wishka.wishlist.api.WishlistInfo;
import pl.wishka.wishlist.api.Wishlists;
import pl.wishka.wishlist.domain.Wishlist;
import pl.wishka.wishlist.domain.WishlistItem;
import pl.wishka.wishlist.domain.WishlistItemRepository;
import pl.wishka.wishlist.domain.WishlistRepository;

@Service
@Transactional(readOnly = true)
class WishlistsService implements Wishlists {

    private final WishlistRepository wishlists;
    private final WishlistItemRepository entries;
    private final WishlistService ownerLists;

    WishlistsService(WishlistRepository wishlists, WishlistItemRepository entries, WishlistService ownerLists) {
        this.wishlists = wishlists;
        this.entries = entries;
        this.ownerLists = ownerLists;
    }

    @Override
    public Optional<WishlistInfo> findById(long wishlistId) {
        return wishlists.findById(wishlistId).map(this::info);
    }

    @Override
    public List<WishlistInfo> findAllById(Collection<Long> wishlistIds) {
        if (wishlistIds.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Long>> itemIds = entries.findByWishlistIdInOrderByPositionAscIdAsc(wishlistIds).stream()
                .collect(Collectors.groupingBy(
                        WishlistItem::getWishlistId, Collectors.mapping(WishlistItem::getItemId, Collectors.toList())));
        return wishlists.findByIdInOrderByCreatedAtDescIdDesc(wishlistIds).stream()
                .map(list -> info(list, itemIds.getOrDefault(list.getId(), List.of())))
                .toList();
    }

    @Override
    public Optional<WishlistInfo> findByShareToken(String shareToken) {
        return wishlists.findByShareToken(shareToken).map(this::info);
    }

    @Override
    public OwnerWishlistDetail ownerView(long ownerId, long wishlistId) {
        return ownerLists.get(ownerId, wishlistId);
    }

    private WishlistInfo info(Wishlist list) {
        return info(
                list,
                entries.findByWishlistIdOrderByPositionAscIdAsc(list.getId()).stream()
                        .map(WishlistItem::getItemId)
                        .toList());
    }

    private static WishlistInfo info(Wishlist list, List<Long> itemIds) {
        return new WishlistInfo(
                list.getId(),
                list.getOwnerId(),
                list.getName(),
                list.getOccasion(),
                list.getOccasionLabel(),
                list.getOccasionDate(),
                itemIds,
                list.getCreatedAt());
    }
}
