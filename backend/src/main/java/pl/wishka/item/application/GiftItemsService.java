package pl.wishka.item.application;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pl.wishka.item.api.GiftItem;
import pl.wishka.item.api.GiftItems;
import pl.wishka.item.api.ItemStatus;
import pl.wishka.item.domain.Item;
import pl.wishka.item.domain.ItemRepository;

@Service
@Transactional(readOnly = true)
class GiftItemsService implements GiftItems {

    private final ItemRepository items;

    GiftItemsService(ItemRepository items) {
        this.items = items;
    }

    @Override
    public List<GiftItem> findActive(List<Long> itemIds) {
        if (itemIds.isEmpty()) {
            return List.of();
        }
        Map<Long, Item> byId = items.findByIdInAndStatus(itemIds, ItemStatus.ACTIVE).stream()
                .collect(Collectors.toMap(Item::getId, Function.identity()));
        return itemIds.stream()
                .map(byId::get)
                .filter(Objects::nonNull)
                .map(GiftItemsService::giftItem)
                .toList();
    }

    @Override
    public Set<Long> activeAmong(Collection<Long> itemIds) {
        return itemIds.isEmpty() ? Set.of() : new HashSet<>(items.findIdsByIdInAndStatus(itemIds, ItemStatus.ACTIVE));
    }

    private static GiftItem giftItem(Item item) {
        return new GiftItem(
                item.getId(),
                item.getName(),
                item.getUrl(),
                item.getImageId() == null ? null : ImageService.publicUrl(item.getImageId()),
                item.getDescription(),
                item.getPrice(),
                item.getCurrency(),
                item.getPriority());
    }
}
