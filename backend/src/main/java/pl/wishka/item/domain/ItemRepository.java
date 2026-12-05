package pl.wishka.item.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pl.wishka.item.api.ItemStatus;

public interface ItemRepository extends JpaRepository<Item, Long> {

    /** Owner check built into the lookup: another user's item is simply "not found" (404, never 403). */
    Optional<Item> findByIdAndOwnerId(long id, long ownerId);

    List<Item> findByOwnerIdAndStatusInOrderByStatusChangedAtDescIdDesc(long ownerId, Collection<ItemStatus> statuses);

    long countByOwnerIdAndStatusIn(long ownerId, Collection<ItemStatus> statuses);
}
