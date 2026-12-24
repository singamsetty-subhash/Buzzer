package com.buzzerx.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "competitions")
public class Competition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 180)
    private String name;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private CompetitionStatus status = CompetitionStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_buzzer_mode", nullable = false, length = 40)
    private BuzzerMode defaultBuzzerMode = BuzzerMode.FIRST_PRESS_AUTO_LOCK;

    @Column(name = "default_max_winners", nullable = false)
    private int defaultMaxWinners = 1;

    @Column(name = "active_round_id")
    private Long activeRoundId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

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
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public CompetitionStatus getStatus() { return status; }
    public void setStatus(CompetitionStatus status) { this.status = status; }
    public BuzzerMode getDefaultBuzzerMode() { return defaultBuzzerMode; }
    public void setDefaultBuzzerMode(BuzzerMode defaultBuzzerMode) { this.defaultBuzzerMode = defaultBuzzerMode; }
    public int getDefaultMaxWinners() { return defaultMaxWinners; }
    public void setDefaultMaxWinners(int defaultMaxWinners) { this.defaultMaxWinners = defaultMaxWinners; }
    public Long getActiveRoundId() { return activeRoundId; }
    public void setActiveRoundId(Long activeRoundId) { this.activeRoundId = activeRoundId; }
    public User getCreatedBy() { return createdBy; }
    public void setCreatedBy(User createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
