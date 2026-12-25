package com.buzzerx.repository;

import com.buzzerx.entity.AdminAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface AdminActionRepository extends JpaRepository<AdminAction, Long> {
    Page<AdminAction> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<AdminAction> findByRoundIdOrderByCreatedAtDesc(Long roundId, Pageable pageable);
    List<AdminAction> findTop50ByOrderByCreatedAtDesc();

    @Modifying(flushAutomatically = true)
    @Query("UPDATE AdminAction a SET a.roundId = NULL WHERE a.roundId = :roundId")
    int detachRound(@Param("roundId") Long roundId);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE AdminAction a SET a.targetUserId = NULL WHERE a.targetUserId = :userId")
    int detachTargetUser(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE AdminAction a SET a.adminUserId = :newAdminId WHERE a.adminUserId = :oldUserId")
    int reassignAdminUser(@Param("oldUserId") Long oldUserId, @Param("newAdminId") Long newAdminId);
}
