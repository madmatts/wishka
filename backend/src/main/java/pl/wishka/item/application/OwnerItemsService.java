package pl.wishka.item.application;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.api.OwnerItemResponse;
import pl.wishka.item.api.OwnerItems;
import pl.wishka.item.domain.ItemRepository;

@Service
class OwnerItemsService implements OwnerItems {

    private final ItemRepository items;

    OwnerItemsService(ItemRepository items) {
        this.items = items;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OwnerItemResponse> findOwned(long ownerId, Collection<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return List.of();
        }
        return items.findByOwnerIdAndIdIn(ownerId, itemIds).stream()
                .map(item -> OwnerItem.from(item).toResponse())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> activeItemIds(long ownerId) {
        return new HashSet<>(items.findIdsByOwnerIdAndStatus(ownerId, ItemStatus.ACTIVE));
    }
}
