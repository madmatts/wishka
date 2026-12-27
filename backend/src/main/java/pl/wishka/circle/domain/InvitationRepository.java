package pl.wishka.circle.domain;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface InvitationRepository extends JpaRepository<Invitation, Long> {

    Optional<Invitation> findByTokenHash(String tokenHash);

    /** Row lock for accept/decline, so a single-use link can't be used twice by parallel requests. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.tokenHash = :tokenHash")
    Optional<Invitation> findByTokenHashForUpdate(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.id = :id")
    Optional<Invitation> findByIdForUpdate(long id);

    Optional<Invitation> findByIdAndCircleId(long id, long circleId);

    /** Pending invitations claimed by an account, locked: they become memberships once its email is confirmed (D-45). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.claimedByUserId = :userId and i.status = 'PENDING' order by i.id")
    List<Invitation> findPendingClaimsForUpdate(long userId);

    /** The open (not accepted) invitation for an address, if any: at most one by the {@code uq_invitations_open} index. */
    @Query("select i from Invitation i where i.circleId = :circleId and i.email = :email and i.status <> 'ACCEPTED'")
    Optional<Invitation> findOpen(long circleId, String email);

    List<Invitation> findByCircleIdAndStatusInOrderBySentAtDescIdDesc(
            long circleId, Collection<InvitationStatus> statuses);

    List<Invitation> findByCircleIdInAndStatus(Collection<Long> circleIds, InvitationStatus status);

    @Modifying
    @Query("update Invitation i set i.status = 'EXPIRED' where i.status = 'PENDING' and i.expiresAt <= :now")
    int expirePending(Instant now);

    /** Every invitation that holds one of the addresses or was answered by the account (D-47). */
    @Modifying
    @Query("delete from Invitation i where i.email in :addresses or i.acceptedByUserId = :userId "
            + "or i.claimedByUserId = :userId")
    int deleteAbout(long userId, Collection<String> addresses);

    /** Retention: declined and expired invitations hold a non-user's email address; they go after a grace period. */
    @Modifying
    @Query("delete from Invitation i where i.status in ('DECLINED', 'EXPIRED') and i.expiresAt <= :cutoff")
    int deleteStale(Instant cutoff);
}
