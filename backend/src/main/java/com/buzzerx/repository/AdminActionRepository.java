package com.buzzerx.repository;

import com.buzzerx.entity.AdminAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AdminActionRepository extends JpaRepository<AdminAction, Long> {
    Page<AdminAction> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<AdminAction> findByRoundIdOrderByCreatedAtDesc(Long roundId, Pageable pageable);
    List<AdminAction> findTop50ByOrderByCreatedAtDesc();
}
