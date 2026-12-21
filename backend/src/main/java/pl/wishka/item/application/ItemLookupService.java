package pl.wishka.item.application;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.item.api.ItemLookup;
import pl.wishka.item.api.ItemSnapshot;
import pl.wishka.item.domain.Item;
import pl.wishka.item.domain.ItemRepository;

@Service
@Transactional(readOnly = true)
class ItemLookupService implements ItemLookup {

    private final ItemRepository items;

    ItemLookupService(ItemRepository items) {
        this.items = items;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ItemSnapshot> lockActive(long itemId) {
        return items.findActiveForShare(itemId).map(ItemLookupService::snapshot);
    }

    @Override
    public List<ItemSnapshot> findAllById(Collection<Long> itemIds) {
        return itemIds.isEmpty()
                ? List.of()
                : items.findAllById(itemIds).stream()
                        .map(ItemLookupService::snapshot)
                        .toList();
    }

    @Override
    public OptionalLong ownerOf(long itemId) {
        return items.findById(itemId).stream().mapToLong(Item::getOwnerId).findFirst();
    }

    static ItemSnapshot snapshot(Item item) {
        return new ItemSnapshot(
                item.getId(),
                item.getOwnerId(),
                item.getName(),
                item.getUrl(),
                item.getImageId() == null ? null : ImageService.publicUrl(item.getImageId()),
                item.getDescription(),
                item.getPrice(),
                item.getCurrency(),
                item.getStatus());
    }
}
