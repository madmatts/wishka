package pl.wishka.circle.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CircleMemberRepository extends JpaRepository<CircleMember, Long> {

    List<CircleMember> findByCircleIdOrderByJoinedAtAscIdAsc(long circleId);

    List<CircleMember> findByCircleIdInOrderByJoinedAtAscIdAsc(Collection<Long> circleIds);

    List<CircleMember> findByUserIdOrderByJoinedAtAscIdAsc(long userId);

    Optional<CircleMember> findByCircleIdAndUserId(long circleId, long userId);

    /** The address an invitation went to, when somebody else accepted it (D-3). */
    @Modifying
    @Query("update CircleMember m set m.invitedEmail = null where m.invitedEmail in :addresses")
    int forgetInvitedEmails(Collection<String> addresses);

    boolean existsByCircleIdAndUserId(long circleId, long userId);
}
