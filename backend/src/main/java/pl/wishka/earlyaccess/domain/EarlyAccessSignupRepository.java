package pl.wishka.earlyaccess.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EarlyAccessSignupRepository extends JpaRepository<EarlyAccessSignup, Long> {

    Optional<EarlyAccessSignup> findByEmail(String email);

    Optional<EarlyAccessSignup> findByConfirmTokenHash(String confirmTokenHash);

    Optional<EarlyAccessSignup> findByUnsubscribeTokenHash(String unsubscribeTokenHash);

    @Modifying
    @Query("delete from EarlyAccessSignup s where s.email in :addresses")
    int deleteByEmailIn(@Param("addresses") Collection<String> addresses);

    long countByStatus(SignupStatus status);

    List<EarlyAccessSignup> findByStatusOrderByIdAsc(SignupStatus status, Pageable page);

    @Modifying
    @Query("delete from EarlyAccessSignup s where s.status = pl.wishka.earlyaccess.domain.SignupStatus.PENDING "
            + "and s.confirmExpiresAt <= :now")
    int deleteExpiredPending(@Param("now") Instant now);

    @Modifying
    @Query("delete from EarlyAccessSignup s where s.status in :statuses")
    int deleteByStatusIn(@Param("statuses") Collection<SignupStatus> statuses);
}
