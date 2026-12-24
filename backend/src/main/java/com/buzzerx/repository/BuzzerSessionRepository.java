package com.buzzerx.repository;

import com.buzzerx.entity.BuzzerSession;
import com.buzzerx.entity.ConnectionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BuzzerSessionRepository extends JpaRepository<BuzzerSession, Long> {
    Optional<BuzzerSession> findByRoundIdAndUserId(Long roundId, Long userId);
    List<BuzzerSession> findByRoundId(Long roundId);
    Optional<BuzzerSession> findFirstByWsSessionId(String wsSessionId);
    long countByRoundIdAndConnectionStatus(Long roundId, ConnectionStatus status);
}
