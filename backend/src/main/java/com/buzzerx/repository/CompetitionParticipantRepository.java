package com.buzzerx.repository;

import com.buzzerx.entity.CompetitionParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface CompetitionParticipantRepository extends JpaRepository<CompetitionParticipant, Long> {
    Optional<CompetitionParticipant> findByCompetitionIdAndUserId(Long competitionId, Long userId);
    List<CompetitionParticipant> findByCompetitionId(Long competitionId);
    long countByCompetitionIdAndBlockedTrue(Long competitionId);
    long countByCompetitionId(Long competitionId);
    boolean existsByCompetitionIdAndUserId(Long competitionId, Long userId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM CompetitionParticipant cp WHERE cp.user.id = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
