package com.buzzerx.service;

import com.buzzerx.entity.ActivityLog;
import com.buzzerx.entity.AdminAction;
import com.buzzerx.entity.AdminActionType;
import com.buzzerx.repository.ActivityLogRepository;
import com.buzzerx.repository.AdminActionRepository;
import com.buzzerx.util.PrecisionTimestamp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {
    private final AdminActionRepository adminActionRepository;
    private final ActivityLogRepository activityLogRepository;

    public AuditService(AdminActionRepository adminActionRepository, ActivityLogRepository activityLogRepository) {
        this.adminActionRepository = adminActionRepository;
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public AdminAction recordAdminAction(
            Long adminUserId,
            String adminName,
            Long competitionId,
            Long roundId,
            Long targetUserId,
            AdminActionType actionType,
            String details) {
        PrecisionTimestamp ts = PrecisionTimestamp.now();
        AdminAction action = new AdminAction();
        action.setAdminUserId(adminUserId);
        action.setAdminName(adminName);
        action.setCompetitionId(competitionId);
        action.setRoundId(roundId);
        action.setTargetUserId(targetUserId);
        action.setActionType(actionType);
        action.setDetails(details);
        action.setServerEpochSeconds(ts.epochSeconds());
        action.setServerNanos(ts.nanos());
        action.setServerTimestampDisplay(ts.displayString());
        return adminActionRepository.save(action);
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public ActivityLog logActivity(
            Long actorUserId,
            String actorEmail,
            String actorRole,
            String eventType,
            String entityType,
            String entityId,
            String description,
            String clientIp) {
        ActivityLog log = new ActivityLog();
        log.setActorUserId(actorUserId);
        log.setActorEmail(actorEmail);
        log.setActorRole(actorRole);
        log.setEventType(eventType);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDescription(description);
        log.setClientIp(clientIp);
        return activityLogRepository.save(log);
    }
}
