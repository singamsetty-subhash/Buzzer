package com.buzzerx.service;

import com.buzzerx.dto.BuzzerDtos.AdminActionDto;
import com.buzzerx.dto.BuzzerDtos.BuzzerEventDto;
import com.buzzerx.dto.BuzzerDtos.GlobalBuzzerStateMessage;
import com.buzzerx.dto.CompetitionDtos.CompetitionResponse;
import com.buzzerx.dto.CompetitionDtos.RoundResponse;
import com.buzzerx.entity.*;
import com.buzzerx.util.PrecisionTimestamp;

public final class BuzzerMapper {
    private BuzzerMapper() {}

    public static BuzzerEventDto toEventDto(BuzzerEvent e) {
        if (e == null) return null;
        return new BuzzerEventDto(
                e.getEventId(),
                e.getEventSequence(),
                e.getRoundPressSequence(),
                e.getCompetitionId(),
                e.getRoundId(),
                e.getCycleNumber(),
                e.getUserId(),
                e.getParticipantName(),
                e.getStudentId(),
                e.getDepartment(),
                e.getAcceptanceStatus(),
                e.getRejectionReason(),
                e.getIdempotencyKey(),
                e.getServerEpochSeconds(),
                e.getServerNanos(),
                PrecisionTimestamp.formatMicros(e.getServerNanos()),
                PrecisionTimestamp.formatNanosPadded(e.getServerNanos()),
                e.getServerTimestampIso(),
                e.getServerTimestampDisplay(),
                e.getClientEventTimeMs(),
                e.getClientMonotonicMs(),
                e.getWsSessionId(),
                e.getClientIp(),
                e.getProcessingNode()
        );
    }

    public static AdminActionDto toAdminActionDto(AdminAction a) {
        return new AdminActionDto(
                a.getId(),
                a.getAdminUserId(),
                a.getAdminName(),
                a.getCompetitionId(),
                a.getRoundId(),
                a.getTargetUserId(),
                a.getActionType(),
                a.getDetails(),
                a.getServerEpochSeconds(),
                a.getServerNanos(),
                a.getServerTimestampDisplay()
        );
    }

    public static GlobalBuzzerStateMessage toStateMessage(
            Competition comp,
            Round round,
            long acceptedCountInCycle,
            BuzzerEvent firstPress) {
        PrecisionTimestamp now = PrecisionTimestamp.now();
        if (round == null) {
            return new GlobalBuzzerStateMessage(
                    comp != null ? comp.getId() : null,
                    comp != null ? comp.getName() : null,
                    null,
                    null,
                    null,
                    null,
                    comp != null ? comp.getDefaultBuzzerMode() : BuzzerMode.FIRST_PRESS_AUTO_LOCK,
                    comp != null ? comp.getDefaultMaxWinners() : 1,
                    false,
                    false,
                    1,
                    0,
                    0,
                    null,
                    now.displayString(),
                    now.epochSeconds(),
                    now.nanos()
            );
        }
        return new GlobalBuzzerStateMessage(
                comp != null ? comp.getId() : round.getCompetition().getId(),
                comp != null ? comp.getName() : round.getCompetition().getName(),
                round.getId(),
                round.getRoundNumber(),
                round.getName(),
                round.getStatus(),
                round.getBuzzerMode(),
                round.getMaxAcceptedPresses(),
                round.isBuzzerEnabled(),
                round.isAutoLocked(),
                round.getCycleNumber(),
                round.getResetCount(),
                acceptedCountInCycle,
                toEventDto(firstPress),
                now.displayString(),
                now.epochSeconds(),
                now.nanos()
        );
    }

    public static CompetitionResponse toCompetitionResponse(Competition c, long participantCount, long roundCount) {
        return new CompetitionResponse(
                c.getId(),
                c.getName(),
                c.getCode(),
                c.getDescription(),
                c.getStatus(),
                c.getDefaultBuzzerMode(),
                c.getDefaultMaxWinners(),
                c.getActiveRoundId(),
                participantCount,
                roundCount,
                c.getCreatedAt()
        );
    }

    public static RoundResponse toRoundResponse(
            Round r, long acceptedInCycle, long totalAccepted, long totalRejected) {
        return new RoundResponse(
                r.getId(),
                r.getCompetition().getId(),
                r.getCompetition().getName(),
                r.getRoundNumber(),
                r.getName(),
                r.getDescription(),
                r.getStatus(),
                r.getBuzzerMode(),
                r.getMaxAcceptedPresses(),
                r.isBuzzerEnabled(),
                r.isAutoLocked(),
                r.getResetCount(),
                r.getCycleNumber(),
                acceptedInCycle,
                totalAccepted,
                totalRejected,
                r.getOpenedAt(),
                r.getClosedAt(),
                r.getLastEnabledAt(),
                r.getLastDisabledAt(),
                r.getLastResetAt()
        );
    }
}
