package com.buzzerx.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "competition_participants", uniqueConstraints = {
        @UniqueConstraint(name = "uk_comp_participants", columnNames = {"competition_id", "user_id"})
})
public class CompetitionParticipant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "competition_id", nullable = false)
    private Competition competition;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "enrollment_status", nullable = false, length = 30)
    private AccountStatus enrollmentStatus = AccountStatus.APPROVED;

    @Column(name = "is_blocked", nullable = false)
    private boolean blocked = false;

    @Column(name = "block_reason", length = 500)
    private String blockReason;

    @Column(name = "joined_at", nullable = false, updatable = false)
    private Instant joinedAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.joinedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Competition getCompetition() { return competition; }
    public void setCompetition(Competition competition) { this.competition = competition; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public AccountStatus getEnrollmentStatus() { return enrollmentStatus; }
    public void setEnrollmentStatus(AccountStatus enrollmentStatus) { this.enrollmentStatus = enrollmentStatus; }
    public boolean isBlocked() { return blocked; }
    public void setBlocked(boolean blocked) { this.blocked = blocked; }
    public String getBlockReason() { return blockReason; }
    public void setBlockReason(String blockReason) { this.blockReason = blockReason; }
    public Instant getJoinedAt() { return joinedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
