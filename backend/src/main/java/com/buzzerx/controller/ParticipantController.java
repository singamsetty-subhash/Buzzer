package com.buzzerx.controller;

import com.buzzerx.dto.BuzzerDtos.*;
import com.buzzerx.dto.CompetitionDtos.*;
import com.buzzerx.entity.ConnectionStatus;
import com.buzzerx.security.CustomUserDetails;
import com.buzzerx.security.RateLimitFilter;
import com.buzzerx.service.BuzzerEngineService;
import com.buzzerx.service.CompetitionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ParticipantController {
    private final CompetitionService competitionService;
    private final BuzzerEngineService buzzerEngineService;

    public ParticipantController(CompetitionService competitionService, BuzzerEngineService buzzerEngineService) {
        this.competitionService = competitionService;
        this.buzzerEngineService = buzzerEngineService;
    }

    @GetMapping("/competitions")
    public ResponseEntity<List<CompetitionResponse>> listCompetitions() {
        return ResponseEntity.ok(competitionService.listActiveCompetitionsForParticipant());
    }

    @GetMapping("/competitions/{competitionId}/rounds")
    public ResponseEntity<List<RoundResponse>> listRounds(@PathVariable Long competitionId) {
        return ResponseEntity.ok(competitionService.listRounds(competitionId));
    }

    @GetMapping("/buzzer/dashboard")
    public ResponseEntity<ParticipantDashboardDto> dashboard(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(required = false) Long roundId) {
        return ResponseEntity.ok(buzzerEngineService.getParticipantDashboard(user.getId(), roundId));
    }

    @PostMapping("/buzzer/press")
    public ResponseEntity<BuzzerPressResponse> pressBuzzer(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody BuzzerPressRequest req,
            HttpServletRequest http) {
        String ip = RateLimitFilter.resolveClientIp(http);
        String ua = http.getHeader("User-Agent");
        return ResponseEntity.ok(buzzerEngineService.processPress(user.getId(), req, ip, ua));
    }

    @GetMapping("/buzzer/history")
    public ResponseEntity<PageResponse<BuzzerEventDto>> myHistory(
            @AuthenticationPrincipal CustomUserDetails user,
            @RequestParam(required = false) Long roundId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        return ResponseEntity.ok(buzzerEngineService.getEvents(roundId, user.getId(), null, page, size));
    }

    @PostMapping("/buzzer/heartbeat")
    public ResponseEntity<Map<String, Object>> heartbeat(
            @AuthenticationPrincipal CustomUserDetails user,
            @Valid @RequestBody HeartbeatRequest req,
            HttpServletRequest http) {
        buzzerEngineService.recordConnectionStatus(
                user.getId(), req.roundId(), null, ConnectionStatus.CONNECTED,
                RateLimitFilter.resolveClientIp(http), http.getHeader("User-Agent"));
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @MessageMapping("/heartbeat")
    public void wsHeartbeat(HeartbeatRequest req, Principal principal, SimpMessageHeaderAccessor headerAccessor) {
        if (principal instanceof UsernamePasswordAuthenticationToken auth
                && auth.getPrincipal() instanceof CustomUserDetails cud) {
            buzzerEngineService.recordConnectionStatus(
                    cud.getId(), req.roundId(), headerAccessor.getSessionId(),
                    ConnectionStatus.CONNECTED, null, null);
        }
    }
}
