package pl.wishka.item.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ItemImageRepository extends JpaRepository<ItemImage, UUID> {

    @Query("select i.id from ItemImage i where i.ownerId = :ownerId")
    List<UUID> findIdsByOwnerId(long ownerId);

    /** Images no item uses, older than {@code before}: abandoned previews and replaced photos. */
    @Query("""
            select i.id from ItemImage i
            where i.createdAt < :before
              and not exists (select 1 from Item it where it.imageId = i.id)
            """)
    List<UUID> findOrphansCreatedBefore(Instant before);
}
