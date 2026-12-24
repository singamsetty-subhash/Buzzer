package com.buzzerx.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "buzzer_events", uniqueConstraints = {
        @UniqueConstraint(name = "uk_buzzer_events_event_id", columnNames = {"event_id"}),
        @UniqueConstraint(name = "uk_buzzer_events_sequence", columnNames = {"event_sequence"}),
        @UniqueConstraint(name = "uk_buzzer_events_accepted_once", columnNames = {"accepted_unique_key"}),
        @UniqueConstraint(name = "uk_buzzer_events_idempotency", columnNames = {"round_id", "user_id", "idempotency_key"})
})
public class BuzzerEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "event_sequence", nullable = false, unique = true)
    private long eventSequence;

    @Column(name = "round_press_sequence")
    private Integer roundPressSequence;

    @Column(name = "competition_id", nullable = false)
    private Long competitionId;

    @Column(name = "round_id", nullable = false)
    private Long roundId;

    @Column(name = "cycle_number", nullable = false)
    private int cycleNumber = 1;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "participant_name", nullable = false, length = 160)
    private String participantName;

    @Column(name = "student_id", nullable = false, length = 64)
    private String studentId;

    @Column(nullable = false, length = 120)
    private String department;

    @Enumerated(EnumType.STRING)
    @Column(name = "acceptance_status", nullable = false, length = 20)
    private AcceptanceStatus acceptanceStatus;

    @Column(name = "rejection_reason", length = 120)
    private String rejectionReason;

    @Column(name = "accepted_unique_key", unique = true, length = 120)
    private String acceptedUniqueKey;

    @Column(name = "idempotency_key", nullable = false, length = 120)
    private String idempotencyKey;

    @Column(name = "server_epoch_seconds", nullable = false)
    private long serverEpochSeconds;

    @Column(name = "server_nanos", nullable = false)
    private int serverNanos;

    @Column(name = "server_timestamp_iso", nullable = false, length = 40)
    private String serverTimestampIso;

    @Column(name = "server_timestamp_display", nullable = false, length = 40)
    private String serverTimestampDisplay;

    @Column(name = "client_event_time_ms")
    private Long clientEventTimeMs;

    @Column(name = "client_monotonic_ms")
    private Double clientMonotonicMs;

    @Column(name = "ws_session_id", length = 120)
    private String wsSessionId;

    @Column(name = "client_ip", length = 64)
    private String clientIp;

    @Column(name = "user_agent", length = 255)
    private String userAgent;

    @Column(name = "processing_node", length = 80)
    private String processingNode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public long getEventSequence() { return eventSequence; }
    public void setEventSequence(long eventSequence) { this.eventSequence = eventSequence; }
    public Integer getRoundPressSequence() { return roundPressSequence; }
    public void setRoundPressSequence(Integer roundPressSequence) { this.roundPressSequence = roundPressSequence; }
    public Long getCompetitionId() { return competitionId; }
    public void setCompetitionId(Long competitionId) { this.competitionId = competitionId; }
    public Long getRoundId() { return roundId; }
    public void setRoundId(Long roundId) { this.roundId = roundId; }
    public int getCycleNumber() { return cycleNumber; }
    public void setCycleNumber(int cycleNumber) { this.cycleNumber = cycleNumber; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getParticipantName() { return participantName; }
    public void setParticipantName(String participantName) { this.participantName = participantName; }
    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public AcceptanceStatus getAcceptanceStatus() { return acceptanceStatus; }
    public void setAcceptanceStatus(AcceptanceStatus acceptanceStatus) { this.acceptanceStatus = acceptanceStatus; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
    public String getAcceptedUniqueKey() { return acceptedUniqueKey; }
    public void setAcceptedUniqueKey(String acceptedUniqueKey) { this.acceptedUniqueKey = acceptedUniqueKey; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public long getServerEpochSeconds() { return serverEpochSeconds; }
    public void setServerEpochSeconds(long serverEpochSeconds) { this.serverEpochSeconds = serverEpochSeconds; }
    public int getServerNanos() { return serverNanos; }
    public void setServerNanos(int serverNanos) { this.serverNanos = serverNanos; }
    public String getServerTimestampIso() { return serverTimestampIso; }
    public void setServerTimestampIso(String serverTimestampIso) { this.serverTimestampIso = serverTimestampIso; }
    public String getServerTimestampDisplay() { return serverTimestampDisplay; }
    public void setServerTimestampDisplay(String serverTimestampDisplay) { this.serverTimestampDisplay = serverTimestampDisplay; }
    public Long getClientEventTimeMs() { return clientEventTimeMs; }
    public void setClientEventTimeMs(Long clientEventTimeMs) { this.clientEventTimeMs = clientEventTimeMs; }
    public Double getClientMonotonicMs() { return clientMonotonicMs; }
    public void setClientMonotonicMs(Double clientMonotonicMs) { this.clientMonotonicMs = clientMonotonicMs; }
    public String getWsSessionId() { return wsSessionId; }
    public void setWsSessionId(String wsSessionId) { this.wsSessionId = wsSessionId; }
    public String getClientIp() { return clientIp; }
    public void setClientIp(String clientIp) { this.clientIp = clientIp; }
    public String getUserAgent() { return userAgent; }
    public void setUserAgent(String userAgent) { this.userAgent = userAgent; }
    public String getProcessingNode() { return processingNode; }
    public void setProcessingNode(String processingNode) { this.processingNode = processingNode; }
    public Instant getCreatedAt() { return createdAt; }
}
