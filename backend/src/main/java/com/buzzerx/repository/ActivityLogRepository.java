package com.buzzerx.repository;

import com.buzzerx.entity.ActivityLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    Page<ActivityLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE ActivityLog l SET l.actorUserId = NULL WHERE l.actorUserId = :userId")
    int detachActorUser(@Param("userId") Long userId);
}
