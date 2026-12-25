package com.buzzerx.repository;

import com.buzzerx.entity.AcceptanceStatus;
import com.buzzerx.entity.BuzzerEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface BuzzerEventRepository extends JpaRepository<BuzzerEvent, Long> {
    @Query("SELECT COALESCE(MAX(e.eventSequence), 0) FROM BuzzerEvent e")
    long findMaxEventSequence();

    @Query("SELECT COALESCE(MAX(e.roundPressSequence), 0) FROM BuzzerEvent e WHERE e.roundId = :roundId AND e.cycleNumber = :cycle AND e.acceptanceStatus = com.buzzerx.entity.AcceptanceStatus.ACCEPTED")
    int findMaxRoundPressSequence(@Param("roundId") Long roundId, @Param("cycle") int cycle);

    Optional<BuzzerEvent> findByRoundIdAndUserIdAndIdempotencyKey(Long roundId, Long userId, String idempotencyKey);

    boolean existsByRoundIdAndCycleNumberAndUserIdAndAcceptanceStatus(
            Long roundId, int cycleNumber, Long userId, AcceptanceStatus status);

    long countByRoundIdAndCycleNumberAndAcceptanceStatus(
            Long roundId, int cycleNumber, AcceptanceStatus status);

    long countByRoundIdAndAcceptanceStatus(Long roundId, AcceptanceStatus status);
    long countByRoundId(Long roundId);
    long countByAcceptanceStatus(AcceptanceStatus status);

    List<BuzzerEvent> findByRoundIdAndCycleNumberAndAcceptanceStatusOrderByRoundPressSequenceAsc(
            Long roundId, int cycleNumber, AcceptanceStatus status);

    List<BuzzerEvent> findByRoundIdOrderByEventSequenceAsc(Long roundId);

    Page<BuzzerEvent> findByRoundIdOrderByEventSequenceDesc(Long roundId, Pageable pageable);

    Page<BuzzerEvent> findByUserIdOrderByEventSequenceDesc(Long userId, Pageable pageable);

    Page<BuzzerEvent> findByRoundIdAndUserIdOrderByEventSequenceDesc(Long roundId, Long userId, Pageable pageable);

    Page<BuzzerEvent> findByRoundIdAndAcceptanceStatusOrderByEventSequenceDesc(
            Long roundId, AcceptanceStatus status, Pageable pageable);

    List<BuzzerEvent> findTop100ByOrderByEventSequenceDesc();

    Page<BuzzerEvent> findAllByOrderByEventSequenceDesc(Pageable pageable);

    @Query("""
        SELECT e.userId, e.participantName, e.studentId, e.department,
               COUNT(e.id),
               SUM(CASE WHEN e.acceptanceStatus = com.buzzerx.entity.AcceptanceStatus.ACCEPTED THEN 1 ELSE 0 END),
               SUM(CASE WHEN e.acceptanceStatus = com.buzzerx.entity.AcceptanceStatus.REJECTED THEN 1 ELSE 0 END),
               SUM(CASE WHEN e.roundPressSequence = 1 THEN 1 ELSE 0 END)
        FROM BuzzerEvent e
        WHERE (:roundId IS NULL OR e.roundId = :roundId)
        GROUP BY e.userId, e.participantName, e.studentId, e.department
        ORDER BY SUM(CASE WHEN e.acceptanceStatus = com.buzzerx.entity.AcceptanceStatus.ACCEPTED THEN 1 ELSE 0 END) DESC,
                 SUM(CASE WHEN e.roundPressSequence = 1 THEN 1 ELSE 0 END) DESC
        """)
    List<Object[]> aggregateParticipantStats(@Param("roundId") Long roundId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM BuzzerEvent e WHERE e.roundId = :roundId")
    int deleteByRoundId(@Param("roundId") Long roundId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM BuzzerEvent e WHERE e.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
