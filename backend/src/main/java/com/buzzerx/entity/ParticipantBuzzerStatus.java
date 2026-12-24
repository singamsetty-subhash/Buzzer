package com.buzzerx.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "participant_buzzer_status", uniqueConstraints = {
        @UniqueConstraint(name = "uk_part_buzzer_status_round_user", columnNames = {"round_id", "user_id"})
})
public class ParticipantBuzzerStatus {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "competition_id", nullable = false)
    private Long competitionId;

    @Column(name = "round_id", nullable = false)
    private Long roundId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "buzzer_state", nullable = false, length = 30)
    private ParticipantBuzzerState buzzerState = ParticipantBuzzerState.DISABLED;

    @Column(name = "is_blocked", nullable = false)
    private boolean blocked = false;

    @Column(name = "has_pressed_in_cycle", nullable = false)
    private boolean hasPressedInCycle = false;

    @Column(name = "last_press_sequence")
    private Integer lastPressSequence;

    @Column(name = "last_event_id", length = 64)
    private String lastEventId;

    @Column(name = "last_server_epoch_seconds")
    private Long lastServerEpochSeconds;

    @Column(name = "last_server_nanos")
    private Integer lastServerNanos;

    @Column(name = "accepted_press_count", nullable = false)
    private int acceptedPressCount = 0;

    @Column(name = "rejected_press_count", nullable = false)
    private int rejectedPressCount = 0;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getCompetitionId() { return competitionId; }
    public void setCompetitionId(Long competitionId) { this.competitionId = competitionId; }
    public Long getRoundId() { return roundId; }
    public void setRoundId(Long roundId) { this.roundId = roundId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public ParticipantBuzzerState getBuzzerState() { return buzzerState; }
    public void setBuzzerState(ParticipantBuzzerState buzzerState) { this.buzzerState = buzzerState; }
    public boolean isBlocked() { return blocked; }
    public void setBlocked(boolean blocked) { this.blocked = blocked; }
    public boolean isHasPressedInCycle() { return hasPressedInCycle; }
    public void setHasPressedInCycle(boolean hasPressedInCycle) { this.hasPressedInCycle = hasPressedInCycle; }
    public Integer getLastPressSequence() { return lastPressSequence; }
    public void setLastPressSequence(Integer lastPressSequence) { this.lastPressSequence = lastPressSequence; }
    public String getLastEventId() { return lastEventId; }
    public void setLastEventId(String lastEventId) { this.lastEventId = lastEventId; }
    public Long getLastServerEpochSeconds() { return lastServerEpochSeconds; }
    public void setLastServerEpochSeconds(Long lastServerEpochSeconds) { this.lastServerEpochSeconds = lastServerEpochSeconds; }
    public Integer getLastServerNanos() { return lastServerNanos; }
    public void setLastServerNanos(Integer lastServerNanos) { this.lastServerNanos = lastServerNanos; }
    public int getAcceptedPressCount() { return acceptedPressCount; }
    public void setAcceptedPressCount(int acceptedPressCount) { this.acceptedPressCount = acceptedPressCount; }
    public int getRejectedPressCount() { return rejectedPressCount; }
    public void setRejectedPressCount(int rejectedPressCount) { this.rejectedPressCount = rejectedPressCount; }
    public Instant getUpdatedAt() { return updatedAt; }
}
