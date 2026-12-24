package com.buzzerx.dto;

import com.buzzerx.entity.BuzzerMode;
import com.buzzerx.entity.CompetitionStatus;
import com.buzzerx.entity.RoundStatus;
import jakarta.validation.constraints.*;
import java.time.Instant;

public class CompetitionDtos {
    public record CreateCompetitionRequest(
            @NotBlank @Size(min = 2, max = 180) String name,
            @NotBlank @Size(min = 2, max = 40) String code,
            @Size(max = 2000) String description,
            BuzzerMode defaultBuzzerMode,
            @Min(1) @Max(1000) Integer defaultMaxWinners
    ) {}

    public record UpdateCompetitionRequest(
            @Size(min = 2, max = 180) String name,
            @Size(max = 2000) String description,
            CompetitionStatus status,
            BuzzerMode defaultBuzzerMode,
            @Min(1) @Max(1000) Integer defaultMaxWinners,
            Long activeRoundId
    ) {}

    public record CompetitionResponse(
            Long id,
            String name,
            String code,
            String description,
            CompetitionStatus status,
            BuzzerMode defaultBuzzerMode,
            int defaultMaxWinners,
            Long activeRoundId,
            long participantCount,
            long roundCount,
            Instant createdAt
    ) {}

    public record CreateRoundRequest(
            @NotBlank @Size(min = 2, max = 180) String name,
            @Size(max = 500) String description,
            BuzzerMode buzzerMode,
            @Min(1) @Max(1000) Integer maxAcceptedPresses
    ) {}

    public record UpdateRoundModeRequest(
            @NotNull BuzzerMode buzzerMode,
            @Min(1) @Max(1000) Integer maxAcceptedPresses
    ) {}

    public record RoundResponse(
            Long id,
            Long competitionId,
            String competitionName,
            int roundNumber,
            String name,
            String description,
            RoundStatus status,
            BuzzerMode buzzerMode,
            int maxAcceptedPresses,
            boolean buzzerEnabled,
            boolean autoLocked,
            int resetCount,
            int cycleNumber,
            long acceptedCountInCycle,
            long totalAcceptedCount,
            long totalRejectedCount,
            Instant openedAt,
            Instant closedAt,
            Instant lastEnabledAt,
            Instant lastDisabledAt,
            Instant lastResetAt
    ) {}
}
