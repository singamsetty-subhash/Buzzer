package com.buzzerx.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "admin_actions")
public class AdminAction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_user_id", nullable = false)
    private Long adminUserId;

    @Column(name = "admin_name", nullable = false, length = 160)
    private String adminName;

    @Column(name = "competition_id")
    private Long competitionId;

    @Column(name = "round_id")
    private Long roundId;

    @Column(name = "target_user_id")
    private Long targetUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 60)
    private AdminActionType actionType;

    @Column(length = 1000)
    private String details;

    @Column(name = "server_epoch_seconds", nullable = false)
    private long serverEpochSeconds;

    @Column(name = "server_nanos", nullable = false)
    private int serverNanos;

    @Column(name = "server_timestamp_display", nullable = false, length = 40)
    private String serverTimestampDisplay;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getAdminUserId() { return adminUserId; }
    public void setAdminUserId(Long adminUserId) { this.adminUserId = adminUserId; }
    public String getAdminName() { return adminName; }
    public void setAdminName(String adminName) { this.adminName = adminName; }
    public Long getCompetitionId() { return competitionId; }
    public void setCompetitionId(Long competitionId) { this.competitionId = competitionId; }
    public Long getRoundId() { return roundId; }
    public void setRoundId(Long roundId) { this.roundId = roundId; }
    public Long getTargetUserId() { return targetUserId; }
    public void setTargetUserId(Long targetUserId) { this.targetUserId = targetUserId; }
    public AdminActionType getActionType() { return actionType; }
    public void setActionType(AdminActionType actionType) { this.actionType = actionType; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
    public long getServerEpochSeconds() { return serverEpochSeconds; }
    public void setServerEpochSeconds(long serverEpochSeconds) { this.serverEpochSeconds = serverEpochSeconds; }
    public int getServerNanos() { return serverNanos; }
    public void setServerNanos(int serverNanos) { this.serverNanos = serverNanos; }
    public String getServerTimestampDisplay() { return serverTimestampDisplay; }
    public void setServerTimestampDisplay(String serverTimestampDisplay) { this.serverTimestampDisplay = serverTimestampDisplay; }
    public Instant getCreatedAt() { return createdAt; }
}
