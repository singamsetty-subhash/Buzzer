package com.buzzerx.repository;

import com.buzzerx.entity.Round;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface RoundRepository extends JpaRepository<Round, Long> {
    List<Round> findByCompetitionIdOrderByRoundNumberAsc(Long competitionId);
    Optional<Round> findByCompetitionIdAndRoundNumber(Long competitionId, int roundNumber);

    @Query("SELECT COALESCE(MAX(r.roundNumber), 0) FROM Round r WHERE r.competition.id = :compId")
    int findMaxRoundNumber(@Param("compId") Long competitionId);
}
