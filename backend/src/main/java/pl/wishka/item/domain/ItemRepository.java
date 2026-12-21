package pl.wishka.item.domain;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import pl.wishka.item.api.ItemStatus;

public interface ItemRepository extends JpaRepository<Item, Long> {

    /** Owner check built into the lookup: another user's item is simply "not found" (404, never 403). */
    Optional<Item> findByIdAndOwnerId(long id, long ownerId);

    List<Item> findByOwnerIdAndStatusInOrderByStatusChangedAtDescIdDesc(long ownerId, Collection<ItemStatus> statuses);

    List<Item> findByOwnerIdAndIdIn(long ownerId, Collection<Long> ids);

    @Query("select i.id from Item i where i.ownerId = :ownerId and i.status = :status")
    List<Long> findIdsByOwnerIdAndStatus(long ownerId, ItemStatus status);

    List<Item> findByIdInAndStatus(Collection<Long> ids, ItemStatus status);

    @Query("select i.id from Item i where i.id in :ids and i.status = :status")
    List<Long> findIdsByIdInAndStatus(Collection<Long> ids, ItemStatus status);

    long countByOwnerIdAndStatusIn(long ownerId, Collection<ItemStatus> statuses);

    /** {@code SELECT ... FOR SHARE}: waits for a running edit by the owner and holds off the next one. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select i from Item i where i.id = :id and i.status = pl.wishka.item.api.ItemStatus.ACTIVE")
    Optional<Item> findActiveForShare(long id);
}
