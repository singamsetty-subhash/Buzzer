package com.buzzerx.dto;

import com.buzzerx.entity.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public class BuzzerDtos {
    public record BuzzerPressRequest(
            @NotNull Long roundId,
            @NotBlank String idempotencyKey,
            Long clientEventTimeMs,
            Double clientMonotonicMs
    ) {}

    public record BuzzerEventDto(
            String eventId,
            long eventSequence,
            Integer roundPressSequence,
            Long competitionId,
            Long roundId,
            int cycleNumber,
            Long userId,
            String participantName,
            String studentId,
            String department,
            AcceptanceStatus acceptanceStatus,
            String rejectionReason,
            String idempotencyKey,
            long serverEpochSeconds,
            int serverNanos,
            String microsecondComponent,
            String nanosecondComponent,
            String serverTimestampIso,
            String serverTimestampDisplay,
            Long clientEventTimeMs,
            Double clientMonotonicMs,
            String wsSessionId,
            String clientIp,
            String processingNode
    ) {}

    public record BuzzerPressResponse(
            boolean accepted,
            boolean duplicateIdempotentReplay,
            String message,
            String rejectionReason,
            ParticipantBuzzerState currentBuzzerState,
            Integer roundPressSequence,
            BuzzerEventDto event
    ) {}

    public record GlobalBuzzerStateMessage(
            Long competitionId,
            String competitionName,
            Long roundId,
            Integer roundNumber,
            String roundName,
            RoundStatus roundStatus,
            BuzzerMode buzzerMode,
            int maxAcceptedPresses,
            boolean buzzerEnabled,
            boolean autoLocked,
            int cycleNumber,
            int resetCount,
            long acceptedCountInCycle,
            BuzzerEventDto firstPress,
            String serverTimestampDisplay,
            long serverEpochSeconds,
            int serverNanos
    ) {}

    public record ParticipantRowDto(
            int serialNumber,
            Long userId,
            String fullName,
            String email,
            String studentId,
            String college,
            String department,
            String phone,
            String yearOfStudy,
            AccountStatus registrationStatus,
            ParticipantBuzzerState buzzerStatus,
            boolean blocked,
            boolean hasPressedInCycle,
            Integer pressSequence,
            String pressTimestampDisplay,
            Long pressEpochSeconds,
            Integer pressNanos,
            int acceptedCount,
            int rejectedCount,
            ConnectionStatus connectionStatus
    ) {}

    public record DashboardSummaryDto(
            long totalRegistered,
            long approvedParticipants,
            long pendingParticipants,
            long activeParticipants,
            long blockedParticipants,
            long connectedParticipants,
            long totalBuzzerPresses,
            long acceptedBuzzerPresses,
            long rejectedBuzzerPresses,
            GlobalBuzzerStateMessage currentState,
            BuzzerEventDto firstPress,
            List<BuzzerEventDto> pressSequence
    ) {}

    public record ParticipantDashboardDto(
            Long userId,
            String fullName,
            String studentId,
            String college,
            String department,
            AccountStatus registrationStatus,
            Long competitionId,
            String competitionName,
            Long roundId,
            Integer roundNumber,
            String roundName,
            RoundStatus roundStatus,
            BuzzerMode buzzerMode,
            int maxAcceptedPresses,
            int cycleNumber,
            boolean globalBuzzerEnabled,
            boolean autoLocked,
            boolean blocked,
            ParticipantBuzzerState buzzerState,
            Integer myPressSequence,
            String myPressTimestampDisplay,
            Long myPressEpochSeconds,
            Integer myPressNanos,
            String myLastEventId,
            long acceptedCountInCycle,
            ConnectionStatus connectionStatus,
            List<BuzzerEventDto> recentHistory
    ) {}

    public record ParticipantActionRequest(
            String reason
    ) {}

    public record RejectionRequest(
            String reason
    ) {}

    public record AdminActionDto(
            Long id,
            Long adminUserId,
            String adminName,
            Long competitionId,
            Long roundId,
            Long targetUserId,
            AdminActionType actionType,
            String details,
            long serverEpochSeconds,
            int serverNanos,
            String serverTimestampDisplay
    ) {}

    public record ParticipantStatDto(
            Long userId,
            String participantName,
            String studentId,
            String department,
            long totalPresses,
            long acceptedPresses,
            long rejectedPresses,
            long firstPressWins
    ) {}

    public record RoundStatDto(
            Long roundId,
            int roundNumber,
            String roundName,
            BuzzerMode buzzerMode,
            RoundStatus status,
            int resetCount,
            long totalPresses,
            long acceptedPresses,
            long rejectedPresses,
            BuzzerEventDto firstPress
    ) {}

    public record AnalyticsOverviewDto(
            long totalPresses,
            long acceptedPresses,
            long rejectedPresses,
            BuzzerEventDto firstPress,
            List<BuzzerEventDto> pressSequence,
            List<ParticipantStatDto> participantStats,
            List<RoundStatDto> roundStats,
            List<AdminActionDto> recentAdminActions
    ) {}

    public record PageResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record HeartbeatRequest(
            @NotNull Long roundId
    ) {}
}
