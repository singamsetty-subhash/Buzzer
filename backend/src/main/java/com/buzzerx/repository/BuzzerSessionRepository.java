package com.buzzerx.repository;

import com.buzzerx.entity.BuzzerSession;
import com.buzzerx.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface BuzzerSessionRepository extends JpaRepository<BuzzerSession, Long> {
    Optional<BuzzerSession> findByRoundIdAndUserId(Long roundId, Long userId);
    List<BuzzerSession> findByRoundId(Long roundId);
    Optional<BuzzerSession> findFirstByWsSessionId(String wsSessionId);
    long countByRoundIdAndConnectionStatus(Long roundId, ConnectionStatus status);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM BuzzerSession s WHERE s.roundId = :roundId")
    int deleteByRoundId(@Param("roundId") Long roundId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM BuzzerSession s WHERE s.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
