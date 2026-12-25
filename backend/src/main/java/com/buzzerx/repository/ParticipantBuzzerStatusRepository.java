package com.buzzerx.repository;

import com.buzzerx.entity.ParticipantBuzzerState;
import com.buzzerx.entity.ParticipantBuzzerStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ParticipantBuzzerStatusRepository extends JpaRepository<ParticipantBuzzerStatus, Long> {
    Optional<ParticipantBuzzerStatus> findByRoundIdAndUserId(Long roundId, Long userId);
    List<ParticipantBuzzerStatus> findByRoundId(Long roundId);
    long countByRoundIdAndBlockedTrue(Long roundId);
    long countByRoundIdAndBuzzerState(Long roundId, ParticipantBuzzerState state);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ParticipantBuzzerStatus s
        SET s.buzzerState = :state
        WHERE s.roundId = :roundId AND s.blocked = false AND s.hasPressedInCycle = false
        """)
    int bulkUpdateUnblockedUnpressedState(@Param("roundId") Long roundId, @Param("state") ParticipantBuzzerState state);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ParticipantBuzzerStatus s
        SET s.buzzerState = CASE WHEN s.blocked = true THEN com.buzzerx.entity.ParticipantBuzzerState.BLOCKED
                                 ELSE com.buzzerx.entity.ParticipantBuzzerState.DISABLED END,
            s.hasPressedInCycle = false,
            s.lastPressSequence = NULL,
            s.lastEventId = NULL,
            s.lastServerEpochSeconds = NULL,
            s.lastServerNanos = NULL
        WHERE s.roundId = :roundId
        """)
    int resetForNewCycle(@Param("roundId") Long roundId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ParticipantBuzzerStatus s WHERE s.roundId = :roundId")
    int deleteByRoundId(@Param("roundId") Long roundId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ParticipantBuzzerStatus s WHERE s.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
