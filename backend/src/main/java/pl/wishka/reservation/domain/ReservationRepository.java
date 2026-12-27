package pl.wishka.reservation.domain;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    String ACTIVE = "r.status in ('CONFIRMED', 'FULFILLED')";

    @Query("select r from Reservation r where r.itemId in :itemIds and " + ACTIVE)
    List<Reservation> findActive(Collection<Long> itemIds);

    @Query("select r from Reservation r where r.itemId = :itemId and " + ACTIVE)
    Optional<Reservation> findActive(long itemId);

    /** Row lock: the owner's changes, the reserver's actions and the due-date job take turns. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.itemId = :itemId and " + ACTIVE)
    Optional<Reservation> findActiveForUpdate(long itemId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.itemId in :itemIds and " + ACTIVE + " order by r.id")
    List<Reservation> findActiveForUpdate(Collection<Long> itemIds);

    /** Someone else's reservation is simply not found. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id and r.userId = :userId and " + ACTIVE)
    Optional<Reservation> findOwnActiveForUpdate(long id, long userId);

    List<Reservation> findByUserIdAndStatusOrderByDueAtAscIdAsc(long userId, ReservationStatus status);

    List<Reservation> findByUserIdAndStatusNotOrderByEndedAtDescIdDesc(
            long userId, ReservationStatus status, Limit limit);

    @Query(nativeQuery = true, value = """
            select * from reservations where status = 'CONFIRMED' and due_at <= :now
            order by id limit 100 for update skip locked""")
    List<Reservation> lockOverdue(Instant now);

    @Query(nativeQuery = true, value = """
            select * from reservations where status = 'CONFIRMED' and remind_at <= :now and due_at > :now
            order by id limit 100 for update skip locked""")
    List<Reservation> lockToRemind(Instant now);
}
