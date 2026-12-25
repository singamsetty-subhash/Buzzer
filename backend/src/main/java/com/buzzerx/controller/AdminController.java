package com.buzzerx.controller;

import com.buzzerx.dto.BuzzerDtos.*;
import com.buzzerx.dto.CompetitionDtos.*;
import com.buzzerx.entity.AcceptanceStatus;
import com.buzzerx.entity.AccountStatus;
import com.buzzerx.entity.ActivityLog;
import com.buzzerx.repository.ActivityLogRepository;
import com.buzzerx.security.CustomUserDetails;
import com.buzzerx.service.AnalyticsExportService;
import com.buzzerx.service.BuzzerEngineService;
import com.buzzerx.service.CompetitionService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {
    private final BuzzerEngineService buzzerEngineService;
    private final CompetitionService competitionService;
    private final AnalyticsExportService analyticsExportService;
    private final ActivityLogRepository activityLogRepository;

    public AdminController(
            BuzzerEngineService buzzerEngineService,
            CompetitionService competitionService,
            AnalyticsExportService analyticsExportService,
            ActivityLogRepository activityLogRepository) {
        this.buzzerEngineService = buzzerEngineService;
        this.competitionService = competitionService;
        this.analyticsExportService = analyticsExportService;
        this.activityLogRepository = activityLogRepository;
    }

    // --- Dashboard & Live Table ---

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardSummaryDto> dashboard(@RequestParam(required = false) Long roundId) {
        return ResponseEntity.ok(buzzerEngineService.getAdminDashboardSummary(roundId));
    }

    @GetMapping("/departments")
    public ResponseEntity<List<String>> departments() {
        return ResponseEntity.ok(buzzerEngineService.getDepartments());
    }

    @GetMapping("/participants")
    public ResponseEntity<PageResponse<ParticipantRowDto>> participants(
            @RequestParam(required = false) Long roundId,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir) {
        return ResponseEntity.ok(buzzerEngineService.getParticipantsTable(
                roundId, search, department, status, page, size, sortBy, sortDir));
    }

    // --- Participant Approval & Individual Buzzer Control ---

    @PostMapping("/participants/{userId}/approve")
    public ResponseEntity<Map<String, Object>> approve(
            @PathVariable Long userId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        buzzerEngineService.approveParticipant(userId, admin.getId(), admin.getFullName());
        return ResponseEntity.ok(Map.of("ok", true, "status", "APPROVED"));
    }

    @PostMapping("/participants/{userId}/reject")
    public ResponseEntity<Map<String, Object>> reject(
            @PathVariable Long userId,
            @RequestBody(required = false) RejectionRequest req,
            @AuthenticationPrincipal CustomUserDetails admin) {
        buzzerEngineService.rejectParticipant(userId, req != null ? req.reason() : null, admin.getId(), admin.getFullName());
        return ResponseEntity.ok(Map.of("ok", true, "status", "REJECTED"));
    }

    @PostMapping("/rounds/{roundId}/participants/{userId}/block")
    public ResponseEntity<Map<String, Object>> blockParticipant(
            @PathVariable Long roundId,
            @PathVariable Long userId,
            @RequestBody(required = false) ParticipantActionRequest req,
            @AuthenticationPrincipal CustomUserDetails admin) {
        buzzerEngineService.blockParticipant(roundId, userId, req != null ? req.reason() : null, admin.getId(), admin.getFullName());
        return ResponseEntity.ok(Map.of("ok", true, "buzzerState", "BLOCKED"));
    }

    @PostMapping("/rounds/{roundId}/participants/{userId}/enable")
    public ResponseEntity<Map<String, Object>> enableParticipant(
            @PathVariable Long roundId,
            @PathVariable Long userId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        buzzerEngineService.enableParticipant(roundId, userId, admin.getId(), admin.getFullName());
        return ResponseEntity.ok(Map.of("ok", true, "status", "ENABLED"));
    }

    @GetMapping("/participants/{userId}/history")
    public ResponseEntity<PageResponse<BuzzerEventDto>> participantHistory(
            @PathVariable Long userId,
            @RequestParam(required = false) Long roundId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(buzzerEngineService.getEvents(roundId, userId, null, page, size));
    }

    @DeleteMapping("/participants/{userId}")
    public ResponseEntity<Map<String, Object>> deleteParticipant(
            @PathVariable Long userId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        buzzerEngineService.deleteParticipant(userId, admin.getId(), admin.getFullName());
        return ResponseEntity.ok(Map.of("ok", true, "deletedUserId", userId));
    }

    // --- Competitions & Rounds ---

    @GetMapping("/competitions")
    public ResponseEntity<List<CompetitionResponse>> listCompetitions() {
        return ResponseEntity.ok(competitionService.listAllCompetitions());
    }

    @PostMapping("/competitions")
    public ResponseEntity<CompetitionResponse> createCompetition(
            @Valid @RequestBody CreateCompetitionRequest req,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(competitionService.createCompetition(req, admin.getId(), admin.getFullName()));
    }

    @PutMapping("/competitions/{compId}")
    public ResponseEntity<CompetitionResponse> updateCompetition(
            @PathVariable Long compId,
            @Valid @RequestBody UpdateCompetitionRequest req,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(competitionService.updateCompetition(compId, req, admin.getId(), admin.getFullName()));
    }

    @GetMapping("/competitions/{compId}/rounds")
    public ResponseEntity<List<RoundResponse>> listRounds(@PathVariable Long compId) {
        return ResponseEntity.ok(competitionService.listRounds(compId));
    }

    @PostMapping("/competitions/{compId}/rounds")
    public ResponseEntity<RoundResponse> createRound(
            @PathVariable Long compId,
            @Valid @RequestBody CreateRoundRequest req,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(competitionService.createRound(compId, req, admin.getId(), admin.getFullName()));
    }

    @PostMapping("/rounds/{roundId}/open")
    public ResponseEntity<RoundResponse> openRound(
            @PathVariable Long roundId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(competitionService.openRound(roundId, admin.getId(), admin.getFullName()));
    }

    @PostMapping("/rounds/{roundId}/close")
    public ResponseEntity<RoundResponse> closeRound(
            @PathVariable Long roundId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(competitionService.closeRound(roundId, admin.getId(), admin.getFullName()));
    }

    @PutMapping("/rounds/{roundId}/mode")
    public ResponseEntity<RoundResponse> updateRoundMode(
            @PathVariable Long roundId,
            @Valid @RequestBody UpdateRoundModeRequest req,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(competitionService.updateRoundMode(roundId, req, admin.getId(), admin.getFullName()));
    }

    @DeleteMapping("/rounds/{roundId}")
    public ResponseEntity<Map<String, Object>> deleteRound(
            @PathVariable Long roundId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        buzzerEngineService.deleteRound(roundId, admin.getId(), admin.getFullName());
        return ResponseEntity.ok(Map.of("ok", true, "deletedRoundId", roundId));
    }

    // --- Global Buzzer Controls ---

    @PostMapping("/rounds/{roundId}/buzzer/enable-all")
    public ResponseEntity<GlobalBuzzerStateMessage> enableAll(
            @PathVariable Long roundId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(buzzerEngineService.enableAllBuzzers(roundId, admin.getId(), admin.getFullName()));
    }

    @PostMapping("/rounds/{roundId}/buzzer/disable-all")
    public ResponseEntity<GlobalBuzzerStateMessage> disableAll(
            @PathVariable Long roundId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(buzzerEngineService.disableAllBuzzers(roundId, admin.getId(), admin.getFullName()));
    }

    @PostMapping("/rounds/{roundId}/buzzer/reset")
    public ResponseEntity<GlobalBuzzerStateMessage> resetRound(
            @PathVariable Long roundId,
            @AuthenticationPrincipal CustomUserDetails admin) {
        return ResponseEntity.ok(buzzerEngineService.resetRound(roundId, admin.getId(), admin.getFullName()));
    }

    // --- Events, Analytics & Reports ---

    @GetMapping("/events")
    public ResponseEntity<PageResponse<BuzzerEventDto>> events(
            @RequestParam(required = false) Long roundId,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) AcceptanceStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(buzzerEngineService.getEvents(roundId, userId, status, page, size));
    }

    @GetMapping("/analytics")
    public ResponseEntity<AnalyticsOverviewDto> analytics(@RequestParam(required = false) Long roundId) {
        return ResponseEntity.ok(analyticsExportService.getAnalyticsOverview(roundId));
    }

    @GetMapping("/exports/csv")
    public ResponseEntity<byte[]> exportCsv(@RequestParam(required = false) Long roundId) {
        byte[] data = analyticsExportService.exportCsv(roundId);
        String name = roundId != null ? "buzzerx-round-" + roundId + ".csv" : "buzzerx-all-events.csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(data);
    }

    @GetMapping("/exports/excel")
    public ResponseEntity<byte[]> exportExcel(@RequestParam(required = false) Long roundId) {
        byte[] data = analyticsExportService.exportExcel(roundId);
        String name = roundId != null ? "buzzerx-round-" + roundId + ".xlsx" : "buzzerx-all-events.xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    @GetMapping("/exports/pdf")
    public ResponseEntity<byte[]> exportPdf(@RequestParam(required = false) Long roundId) {
        byte[] data = analyticsExportService.exportPdf(roundId);
        String name = roundId != null ? "buzzerx-round-" + roundId + ".pdf" : "buzzerx-all-events.pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(data);
    }

    @GetMapping("/activity-logs")
    public ResponseEntity<PageResponse<ActivityLog>> activityLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        Page<ActivityLog> res = activityLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size));
        return ResponseEntity.ok(new PageResponse<>(
                res.getContent(), res.getNumber(), res.getSize(), res.getTotalElements(), res.getTotalPages()));
    }
}
