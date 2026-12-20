package pl.wishka.circle.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CircleMemberRepository extends JpaRepository<CircleMember, Long> {

    List<CircleMember> findByCircleIdOrderByJoinedAtAscIdAsc(long circleId);

    List<CircleMember> findByCircleIdInOrderByJoinedAtAscIdAsc(Collection<Long> circleIds);

    List<CircleMember> findByUserIdOrderByJoinedAtAscIdAsc(long userId);

    Optional<CircleMember> findByCircleIdAndUserId(long circleId, long userId);

    boolean existsByCircleIdAndUserId(long circleId, long userId);
}
