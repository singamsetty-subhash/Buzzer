package com.buzzerx.repository;

import com.buzzerx.entity.Competition;
import com.buzzerx.entity.CompetitionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CompetitionRepository extends JpaRepository<Competition, Long> {
    Optional<Competition> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
    List<Competition> findByStatusInOrderByCreatedAtDesc(List<CompetitionStatus> statuses);
    List<Competition> findAllByOrderByCreatedAtDesc();
}
