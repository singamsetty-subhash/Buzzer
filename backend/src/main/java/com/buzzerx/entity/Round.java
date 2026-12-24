package com.buzzerx.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "rounds", uniqueConstraints = {
        @UniqueConstraint(name = "uk_rounds_comp_number", columnNames = {"competition_id", "round_number"})
})
public class Round {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "competition_id", nullable = false)
    private Competition competition;

    @Column(name = "round_number", nullable = false)
    private int roundNumber;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private RoundStatus status = RoundStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "buzzer_mode", nullable = false, length = 40)
    private BuzzerMode buzzerMode = BuzzerMode.FIRST_PRESS_AUTO_LOCK;

    @Column(name = "max_accepted_presses", nullable = false)
    private int maxAcceptedPresses = 1;

    @Column(name = "buzzer_enabled", nullable = false)
    private boolean buzzerEnabled = false;

    @Column(name = "auto_locked", nullable = false)
    private boolean autoLocked = false;

    @Column(name = "reset_count", nullable = false)
    private int resetCount = 0;

    @Column(name = "cycle_number", nullable = false)
    private int cycleNumber = 1;

    @Column(name = "opened_at")
    private Instant openedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "last_enabled_at")
    private Instant lastEnabledAt;

    @Column(name = "last_disabled_at")
    private Instant lastDisabledAt;

    @Column(name = "last_reset_at")
    private Instant lastResetAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Competition getCompetition() { return competition; }
    public void setCompetition(Competition competition) { this.competition = competition; }
    public int getRoundNumber() { return roundNumber; }
    public void setRoundNumber(int roundNumber) { this.roundNumber = roundNumber; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public RoundStatus getStatus() { return status; }
    public void setStatus(RoundStatus status) { this.status = status; }
    public BuzzerMode getBuzzerMode() { return buzzerMode; }
    public void setBuzzerMode(BuzzerMode buzzerMode) { this.buzzerMode = buzzerMode; }
    public int getMaxAcceptedPresses() { return maxAcceptedPresses; }
    public void setMaxAcceptedPresses(int maxAcceptedPresses) { this.maxAcceptedPresses = maxAcceptedPresses; }
    public boolean isBuzzerEnabled() { return buzzerEnabled; }
    public void setBuzzerEnabled(boolean buzzerEnabled) { this.buzzerEnabled = buzzerEnabled; }
    public boolean isAutoLocked() { return autoLocked; }
    public void setAutoLocked(boolean autoLocked) { this.autoLocked = autoLocked; }
    public int getResetCount() { return resetCount; }
    public void setResetCount(int resetCount) { this.resetCount = resetCount; }
    public int getCycleNumber() { return cycleNumber; }
    public void setCycleNumber(int cycleNumber) { this.cycleNumber = cycleNumber; }
    public Instant getOpenedAt() { return openedAt; }
    public void setOpenedAt(Instant openedAt) { this.openedAt = openedAt; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
    public Instant getLastEnabledAt() { return lastEnabledAt; }
    public void setLastEnabledAt(Instant lastEnabledAt) { this.lastEnabledAt = lastEnabledAt; }
    public Instant getLastDisabledAt() { return lastDisabledAt; }
    public void setLastDisabledAt(Instant lastDisabledAt) { this.lastDisabledAt = lastDisabledAt; }
    public Instant getLastResetAt() { return lastResetAt; }
    public void setLastResetAt(Instant lastResetAt) { this.lastResetAt = lastResetAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
