package pl.wishka.circle.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CircleRepository extends JpaRepository<Circle, Long> {

    /** Owner check built into the lookup: someone else's circle is "not found" (404, never 403). */
    Optional<Circle> findByIdAndOwnerId(long id, long ownerId);

    List<Circle> findByOwnerIdOrderByCreatedAtAscIdAsc(long ownerId);

    List<Circle> findByIdIn(Collection<Long> ids);

    long countByOwnerId(long ownerId);
}
