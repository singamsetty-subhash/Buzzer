package com.buzzerx.service;

import com.buzzerx.dto.BuzzerDtos.*;
import com.buzzerx.entity.*;
import com.buzzerx.exception.ApiException;
import com.buzzerx.repository.*;
import com.buzzerx.util.PrecisionTimestamp;
import com.buzzerx.websocket.RealtimeBroadcaster;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Authoritative, race-free BuzzerX processing engine.
 * Acquires per-round lock OUTSIDE DB transaction so every commit completes strictly before
 * the next concurrent press or admin action inspects the round state.
 */
@Service
public class BuzzerEngineService {
    private static final Logger log = LoggerFactory.getLogger(BuzzerEngineService.class);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final RoundRepository roundRepository;
    private final CompetitionRepository competitionRepository;
    private final CompetitionParticipantRepository compParticipantRepository;
    private final ParticipantProfileRepository profileRepository;
    private final ParticipantBuzzerStatusRepository buzzerStatusRepository;
    private final BuzzerEventRepository eventRepository;
    private final BuzzerSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final AdminActionRepository adminActionRepository;
    private final ActivityLogRepository activityLogRepository;
    private final CompetitionService competitionService;
    private final AuditService auditService;
    private final EventSequenceGenerator sequenceGenerator;
    private final RealtimeBroadcaster broadcaster;
    private final TransactionTemplate txTemplate;
    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final boolean redisEnabled;
    private final String instanceId;

    private final ConcurrentHashMap<Long, ReentrantLock> roundLocks = new ConcurrentHashMap<>();

    public BuzzerEngineService(
            RoundRepository roundRepository,
            CompetitionRepository competitionRepository,
            CompetitionParticipantRepository compParticipantRepository,
            ParticipantProfileRepository profileRepository,
            ParticipantBuzzerStatusRepository buzzerStatusRepository,
            BuzzerEventRepository eventRepository,
            BuzzerSessionRepository sessionRepository,
            UserRepository userRepository,
            AdminActionRepository adminActionRepository,
            ActivityLogRepository activityLogRepository,
            CompetitionService competitionService,
            AuditService auditService,
            EventSequenceGenerator sequenceGenerator,
            RealtimeBroadcaster broadcaster,
            PlatformTransactionManager txManager,
            ObjectProvider<StringRedisTemplate> redisProvider,
            @Value("${app.redis.enabled:false}") boolean redisEnabled,
            @Value("${app.instance-id:buzzerx-node-1}") String instanceId) {
        this.roundRepository = roundRepository;
        this.competitionRepository = competitionRepository;
        this.compParticipantRepository = compParticipantRepository;
        this.profileRepository = profileRepository;
        this.buzzerStatusRepository = buzzerStatusRepository;
        this.eventRepository = eventRepository;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.adminActionRepository = adminActionRepository;
        this.activityLogRepository = activityLogRepository;
        this.competitionService = competitionService;
        this.auditService = auditService;
        this.sequenceGenerator = sequenceGenerator;
        this.broadcaster = broadcaster;
        this.txTemplate = new TransactionTemplate(txManager);
        this.redisProvider = redisProvider;
        this.redisEnabled = redisEnabled;
        this.instanceId = instanceId;
    }

    // -------------------------------------------------------------------------
    // GLOBAL ADMIN CONTROLS
    // -------------------------------------------------------------------------

    public GlobalBuzzerStateMessage enableAllBuzzers(Long roundId, Long adminId, String adminName) {
        record TxResult(GlobalBuzzerStateMessage state) {}
        TxResult result = withRoundLock(roundId, () -> txTemplate.execute(status -> {
            Round round = competitionService.getRoundOrThrow(roundId);
            Competition comp = round.getCompetition();

            // Auto-open round if still pending/closed when admin explicitly enables all buzzers
            if (round.getStatus() != RoundStatus.OPEN) {
                round.setStatus(RoundStatus.OPEN);
                if (round.getOpenedAt() == null) round.setOpenedAt(Instant.now());
                round.setClosedAt(null);
            }
            comp.setStatus(CompetitionStatus.ACTIVE);
            comp.setActiveRoundId(round.getId());
            competitionRepository.save(comp);

            // If previous question auto-locked, advance to a fresh cycle so every participant can buzz again
            boolean resetFromAutoLock = round.isAutoLocked();
            if (resetFromAutoLock) {
                round.setCycleNumber(round.getCycleNumber() + 1);
            }

            round.setBuzzerEnabled(true);
            round.setAutoLocked(false);
            round.setLastEnabledAt(Instant.now());
            round = roundRepository.save(round);

            // Batch-load approved profiles, existing enrollments, and existing statuses (eliminates N+1 queries)
            List<ParticipantProfile> approvedProfiles = profileRepository.findByApprovalStatus(AccountStatus.APPROVED);
            Map<Long, CompetitionParticipant> existingCp = new HashMap<>();
            for (CompetitionParticipant cp : compParticipantRepository.findByCompetitionId(comp.getId())) {
                existingCp.put(cp.getUser().getId(), cp);
            }
            Map<Long, ParticipantBuzzerStatus> existingStatus = new HashMap<>();
            for (ParticipantBuzzerStatus s : buzzerStatusRepository.findByRoundId(round.getId())) {
                existingStatus.put(s.getUserId(), s);
            }

            List<CompetitionParticipant> newEnrollments = new ArrayList<>();
            List<ParticipantBuzzerStatus> newStatuses = new ArrayList<>();
            for (ParticipantProfile p : approvedProfiles) {
                Long uid = p.getUser().getId();
                CompetitionParticipant cp = existingCp.get(uid);
                boolean isBlocked = cp != null && cp.isBlocked();
                if (cp == null) {
                    cp = new CompetitionParticipant();
                    cp.setCompetition(comp);
                    cp.setUser(p.getUser());
                    cp.setEnrollmentStatus(AccountStatus.APPROVED);
                    cp.setBlocked(false);
                    newEnrollments.add(cp);
                }
                if (!existingStatus.containsKey(uid)) {
                    ParticipantBuzzerStatus s = new ParticipantBuzzerStatus();
                    s.setCompetitionId(comp.getId());
                    s.setRoundId(round.getId());
                    s.setUserId(uid);
                    s.setBlocked(isBlocked);
                    s.setBuzzerState(isBlocked ? ParticipantBuzzerState.BLOCKED : ParticipantBuzzerState.ENABLED);
                    newStatuses.add(s);
                }
            }
            if (!newEnrollments.isEmpty()) compParticipantRepository.saveAll(newEnrollments);
            if (!newStatuses.isEmpty()) buzzerStatusRepository.saveAll(newStatuses);

            Long compId = comp.getId();
            if (resetFromAutoLock) {
                buzzerStatusRepository.resetForNewCycle(round.getId());
            }
            buzzerStatusRepository.bulkUpdateUnblockedUnpressedState(round.getId(), ParticipantBuzzerState.ENABLED);
            Competition freshComp = competitionRepository.findById(compId).orElse(comp);

            auditService.recordAdminAction(adminId, adminName, compId, round.getId(), null,
                    AdminActionType.ENABLE_ALL, "Started buzzers for Round " + round.getRoundNumber() + " (cycle " + round.getCycleNumber() + ")");

            long accepted = eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(
                    round.getId(), round.getCycleNumber(), AcceptanceStatus.ACCEPTED);
            BuzzerEvent first = findFirstPress(round.getId(), round.getCycleNumber());
            return new TxResult(BuzzerMapper.toStateMessage(freshComp, round, accepted, first));
        }));

        broadcastStateAndParticipants(result.state(), "ENABLE_ALL");
        return result.state();
    }

    public GlobalBuzzerStateMessage disableAllBuzzers(Long roundId, Long adminId, String adminName) {
        GlobalBuzzerStateMessage state = withRoundLock(roundId, () -> txTemplate.execute(status -> {
            Round round = competitionService.getRoundOrThrow(roundId);
            Competition comp = round.getCompetition();
            int completedCycle = round.getCycleNumber();

            // Read completed cycle summary before advancing cycle so admin still sees who won
            long accepted = eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(
                    round.getId(), completedCycle, AcceptanceStatus.ACCEPTED);
            BuzzerEvent first = findFirstPress(round.getId(), completedCycle);

            // Stop AND reset participant states for the next cycle while preserving all historical buzzer_events
            round.setCycleNumber(completedCycle + 1);
            round.setBuzzerEnabled(false);
            round.setAutoLocked(false);
            round.setLastDisabledAt(Instant.now());
            round = roundRepository.save(round);

            Long compId = comp.getId();
            buzzerStatusRepository.resetForNewCycle(round.getId());
            Competition freshComp = competitionRepository.findById(compId).orElse(comp);

            auditService.recordAdminAction(adminId, adminName, compId, round.getId(), null,
                    AdminActionType.DISABLE_ALL, "Stopped buzzers and reset participant pages for Round "
                            + round.getRoundNumber() + " (cycle " + completedCycle + " -> " + round.getCycleNumber()
                            + ", historical events preserved)");

            return BuzzerMapper.toStateMessage(freshComp, round, accepted, first);
        }));

        broadcastStateAndParticipants(state, "DISABLE_ALL");
        return state;
    }

    public GlobalBuzzerStateMessage resetRound(Long roundId, Long adminId, String adminName) {
        GlobalBuzzerStateMessage state = withRoundLock(roundId, () -> txTemplate.execute(status -> {
            Round round = competitionService.getRoundOrThrow(roundId);
            Competition comp = round.getCompetition();

            // Increment cycle number so historical buzzer_events remain completely preserved
            round.setCycleNumber(round.getCycleNumber() + 1);
            round.setResetCount(round.getResetCount() + 1);
            round.setBuzzerEnabled(false); // Always keep disabled after reset!
            round.setAutoLocked(false);
            round.setLastResetAt(Instant.now());
            round = roundRepository.save(round);

            Long compId = comp.getId();
            buzzerStatusRepository.resetForNewCycle(round.getId());
            Competition freshComp = competitionRepository.findById(compId).orElse(comp);

            auditService.recordAdminAction(adminId, adminName, compId, round.getId(), null,
                    AdminActionType.RESET_ROUND, "Reset Round " + round.getRoundNumber() + " to cycle " + round.getCycleNumber()
                            + " (historical events preserved, buzzer kept DISABLED)");

            return BuzzerMapper.toStateMessage(freshComp, round, 0, null);
        }));

        broadcastStateAndParticipants(state, "RESET_ROUND");
        return state;
    }

    // -------------------------------------------------------------------------
    // ADMIN DELETE OPERATIONS (ROUND & PARTICIPANT)
    // -------------------------------------------------------------------------

    public void deleteRound(Long roundId, Long adminId, String adminName) {
        withRoundLock(roundId, () -> {
            txTemplate.executeWithoutResult(tx -> {
                Round round = competitionService.getRoundOrThrow(roundId);
                Competition comp = round.getCompetition();
                Long compId = comp.getId();
                int roundNum = round.getRoundNumber();
                String roundName = round.getName();

                // Detach active_round_id before deleting the round row
                if (roundId.equals(comp.getActiveRoundId())) {
                    comp.setActiveRoundId(null);
                    competitionRepository.save(comp);
                }

                // Clear dependent rows cleanly (no FK violations)
                adminActionRepository.detachRound(roundId);
                eventRepository.deleteByRoundId(roundId);
                sessionRepository.deleteByRoundId(roundId);
                buzzerStatusRepository.deleteByRoundId(roundId);
                roundRepository.delete(round);

                // Reassign active round to the latest remaining round if available
                if (comp.getActiveRoundId() == null) {
                    List<Round> remaining = roundRepository.findByCompetitionIdOrderByRoundNumberAsc(compId);
                    if (!remaining.isEmpty()) {
                        comp.setActiveRoundId(remaining.get(remaining.size() - 1).getId());
                        competitionRepository.save(comp);
                    }
                }

                auditService.recordAdminAction(adminId, adminName, compId, null, null,
                        AdminActionType.DELETE_ROUND,
                        "Deleted Round " + roundNum + ": " + roundName + " (id=" + roundId + ")");
            });
            return null;
        });
        roundLocks.remove(roundId);
        broadcaster.broadcast("/topic/buzzer/round", Map.of("type", "ROUND_DELETED", "roundId", roundId));
    }

    @Transactional
    public void deleteParticipant(Long userId, Long adminId, String adminName) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Participant not found"));
        if (user.getRole() != null && user.getRole().getName() == RoleName.ROLE_ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_DELETE_ADMIN", "Administrator accounts cannot be deleted here");
        }
        ParticipantProfile profile = profileRepository.findByUserId(userId).orElse(null);
        String displayName = user.getFullName();
        String email = user.getEmail();
        String studentId = profile != null ? profile.getStudentId() : "N/A";

        // Detach/reassign all foreign key references cleanly before deleting the user
        adminActionRepository.detachTargetUser(userId);
        adminActionRepository.reassignAdminUser(userId, adminId);
        activityLogRepository.detachActorUser(userId);
        eventRepository.deleteByUserId(userId);
        sessionRepository.deleteByUserId(userId);
        buzzerStatusRepository.deleteByUserId(userId);
        compParticipantRepository.deleteByUserId(userId);
        if (profile != null) {
            profileRepository.delete(profile);
        }
        userRepository.delete(user);

        auditService.recordAdminAction(adminId, adminName, null, null, null,
                AdminActionType.DELETE_PARTICIPANT,
                "Deleted participant " + displayName + " (" + studentId + ", " + email + ")");

        broadcaster.sendToUser(email, "/queue/notifications", Map.of(
                "type", "ACCOUNT_DELETED",
                "message", "Your participant account has been removed by the administrator."
        ));
        broadcaster.broadcast("/topic/buzzer/participants", Map.of("type", "DELETED", "userId", userId));
    }

    // -------------------------------------------------------------------------
    // PARTICIPANT APPROVAL & INDIVIDUAL CONTROLS
    // -------------------------------------------------------------------------

    @Transactional
    public void approveParticipant(Long userId, Long adminId, String adminName) {
        ParticipantProfile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PARTICIPANT_NOT_FOUND", "Participant profile not found"));
        User user = profile.getUser();
        User admin = userRepository.findById(adminId).orElse(null);

        user.setAccountStatus(AccountStatus.APPROVED);
        user.setEnabled(true);
        userRepository.save(user);

        profile.setApprovalStatus(AccountStatus.APPROVED);
        profile.setRejectionReason(null);
        profile.setApprovedBy(admin);
        profile.setApprovedAt(Instant.now());
        profileRepository.save(profile);

        competitionService.enrollParticipantInActiveCompetitions(user);

        auditService.recordAdminAction(adminId, adminName, null, null, userId,
                AdminActionType.APPROVE_PARTICIPANT, "Approved participant " + user.getFullName() + " (" + profile.getStudentId() + ")");

        broadcaster.sendToUser(user.getEmail(), "/queue/notifications", Map.of(
                "type", "APPROVAL_STATUS",
                "status", "APPROVED",
                "message", "Your registration has been approved. You can now join competitions."
        ));
        broadcaster.broadcast("/topic/buzzer/participants", Map.of("type", "APPROVED", "userId", userId));
    }

    @Transactional
    public void rejectParticipant(Long userId, String reason, Long adminId, String adminName) {
        ParticipantProfile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PARTICIPANT_NOT_FOUND", "Participant profile not found"));
        User user = profile.getUser();

        user.setAccountStatus(AccountStatus.REJECTED);
        userRepository.save(user);

        profile.setApprovalStatus(AccountStatus.REJECTED);
        profile.setRejectionReason(reason);
        profileRepository.save(profile);

        auditService.recordAdminAction(adminId, adminName, null, null, userId,
                AdminActionType.REJECT_PARTICIPANT, "Rejected participant " + user.getFullName() + " reason=" + reason);

        broadcaster.sendToUser(user.getEmail(), "/queue/notifications", Map.of(
                "type", "APPROVAL_STATUS",
                "status", "REJECTED",
                "message", reason != null ? reason : "Your registration was rejected by the administrator."
        ));
        broadcaster.broadcast("/topic/buzzer/participants", Map.of("type", "REJECTED", "userId", userId));
    }

    public void blockParticipant(Long roundId, Long userId, String reason, Long adminId, String adminName) {
        withRoundLock(roundId, () -> {
            txTemplate.executeWithoutResult(tx -> {
                Round round = competitionService.getRoundOrThrow(roundId);
                Competition comp = round.getCompetition();
                User user = userRepository.findById(userId)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Participant not found"));

                CompetitionParticipant cp = competitionService.enrollIfAbsent(comp, user);
                cp.setBlocked(true);
                cp.setBlockReason(reason);
                compParticipantRepository.save(cp);

                ParticipantBuzzerStatus s = competitionService.ensureBuzzerStatus(comp.getId(), round.getId(), userId, true);
                s.setBlocked(true);
                s.setBuzzerState(ParticipantBuzzerState.BLOCKED);
                buzzerStatusRepository.save(s);

                auditService.recordAdminAction(adminId, adminName, comp.getId(), round.getId(), userId,
                        AdminActionType.BLOCK_PARTICIPANT, "Blocked participant " + user.getFullName() + (reason != null ? ": " + reason : ""));

                broadcaster.sendToUser(user.getEmail(), "/queue/notifications", Map.of(
                        "type", "PARTICIPANT_BLOCKED",
                        "buzzerState", "BLOCKED",
                        "roundId", roundId,
                        "message", reason != null ? reason : "You have been blocked by the administrator."
                ));
            });
            return null;
        });
        broadcaster.broadcast("/topic/buzzer/participants", Map.of("type", "BLOCKED", "roundId", roundId, "userId", userId));
    }

    public void enableParticipant(Long roundId, Long userId, Long adminId, String adminName) {
        withRoundLock(roundId, () -> {
            txTemplate.executeWithoutResult(tx -> {
                Round round = competitionService.getRoundOrThrow(roundId);
                Competition comp = round.getCompetition();
                User user = userRepository.findById(userId)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "Participant not found"));

                if (user.getAccountStatus() != AccountStatus.APPROVED) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "NOT_APPROVED", "Participant registration must be approved first");
                }

                CompetitionParticipant cp = competitionService.enrollIfAbsent(comp, user);
                cp.setBlocked(false);
                cp.setBlockReason(null);
                compParticipantRepository.save(cp);

                ParticipantBuzzerStatus s = competitionService.ensureBuzzerStatus(comp.getId(), round.getId(), userId, false);
                s.setBlocked(false);
                ParticipantBuzzerState newState = s.isHasPressedInCycle()
                        ? ParticipantBuzzerState.PRESSED
                        : (round.isBuzzerEnabled() && round.getStatus() == RoundStatus.OPEN
                            ? ParticipantBuzzerState.ENABLED
                            : ParticipantBuzzerState.DISABLED);
                s.setBuzzerState(newState);
                buzzerStatusRepository.save(s);

                auditService.recordAdminAction(adminId, adminName, comp.getId(), round.getId(), userId,
                        AdminActionType.ENABLE_PARTICIPANT, "Enabled participant " + user.getFullName() + " (state=" + newState + ")");

                broadcaster.sendToUser(user.getEmail(), "/queue/notifications", Map.of(
                        "type", "PARTICIPANT_ENABLED",
                        "buzzerState", newState.name(),
                        "roundId", roundId,
                        "message", "Your buzzer access has been enabled."
                ));
            });
            return null;
        });
        broadcaster.broadcast("/topic/buzzer/participants", Map.of("type", "ENABLED", "roundId", roundId, "userId", userId));
    }

    // -------------------------------------------------------------------------
    // AUTHORITATIVE BUZZER PRESS PROCESSING
    // -------------------------------------------------------------------------

    public BuzzerPressResponse processPress(
            Long userId,
            BuzzerPressRequest req,
            String clientIp,
            String userAgent) {

        record PressOutcome(
                BuzzerPressResponse response,
                GlobalBuzzerStateMessage updatedState,
                boolean autoLockedTriggered,
                String userEmail
        ) {}

        PressOutcome outcome = withRoundLock(req.roundId(), () -> txTemplate.execute(tx -> {
            // Capture exact server receive instant immediately upon entering authoritative critical section
            PrecisionTimestamp receivedAt = PrecisionTimestamp.now();

            // Profile eagerly loads User, avoiding an extra DB round-trip
            ParticipantProfile profile = profileRepository.findByUserId(userId)
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "PROFILE_REQUIRED", "Only registered participants can press the buzzer"));
            User user = profile.getUser();
            Round round = competitionService.getRoundOrThrow(req.roundId());
            Competition comp = round.getCompetition();

            // 1. Idempotency replay protection
            Optional<BuzzerEvent> replay = eventRepository.findByRoundIdAndUserIdAndIdempotencyKey(
                    round.getId(), userId, req.idempotencyKey().trim());
            if (replay.isPresent()) {
                BuzzerEvent existing = replay.get();
                ParticipantBuzzerStatus st = competitionService.ensureBuzzerStatus(comp.getId(), round.getId(), userId, false);
                boolean acc = existing.getAcceptanceStatus() == AcceptanceStatus.ACCEPTED;
                return new PressOutcome(
                        new BuzzerPressResponse(
                                acc,
                                true,
                                acc ? "BUZZER RECORDED (idempotent replay)" : "Press previously rejected: " + existing.getRejectionReason(),
                                existing.getRejectionReason(),
                                st.getBuzzerState(),
                                existing.getRoundPressSequence(),
                                BuzzerMapper.toEventDto(existing)
                        ),
                        null,
                        false,
                        user.getEmail()
                );
            }

            CompetitionParticipant cp = compParticipantRepository.findByCompetitionIdAndUserId(comp.getId(), userId).orElse(null);
            boolean isBlocked = (cp != null && cp.isBlocked());
            ParticipantBuzzerStatus pStatus = competitionService.ensureBuzzerStatus(comp.getId(), round.getId(), userId, isBlocked);
            if (pStatus.isBlocked()) {
                isBlocked = true;
            }

            String wsSessionId = sessionRepository.findByRoundIdAndUserId(round.getId(), userId)
                    .map(BuzzerSession::getWsSessionId)
                    .orElse(null);

            // Reuse single max-sequence query for both accepted count check and next round press sequence
            int maxRoundSeq = eventRepository.findMaxRoundPressSequence(round.getId(), round.getCycleNumber());
            long acceptedCount = maxRoundSeq;

            // 2. Authoritative eligibility checks
            String rejectionReason = null;
            if (profile.getApprovalStatus() != AccountStatus.APPROVED || user.getAccountStatus() != AccountStatus.APPROVED) {
                rejectionReason = "REGISTRATION_NOT_APPROVED";
            } else if (comp.getStatus() != CompetitionStatus.ACTIVE) {
                rejectionReason = "COMPETITION_NOT_ACTIVE";
            } else if (isBlocked || pStatus.getBuzzerState() == ParticipantBuzzerState.BLOCKED) {
                rejectionReason = "PARTICIPANT_BLOCKED";
            } else if (round.getStatus() != RoundStatus.OPEN) {
                rejectionReason = "ROUND_NOT_OPEN";
            } else if (round.isAutoLocked()) {
                rejectionReason = "ROUND_AUTO_LOCKED";
            } else if (!round.isBuzzerEnabled()) {
                rejectionReason = "BUZZER_DISABLED";
            } else if (pStatus.isHasPressedInCycle()) {
                rejectionReason = "DUPLICATE_PRESS_IN_ROUND";
            } else if (round.getBuzzerMode() == BuzzerMode.FIRST_PRESS_AUTO_LOCK && acceptedCount >= 1) {
                rejectionReason = "ROUND_AUTO_LOCKED";
            } else if (round.getBuzzerMode() == BuzzerMode.MULTIPLE_PARTICIPANT && acceptedCount >= round.getMaxAcceptedPresses()) {
                rejectionReason = "MAX_PRESSES_REACHED";
            }

            // 3. Assign monotonic server event sequence & build immutable event record
            long seq = sequenceGenerator.nextSequence();
            BuzzerEvent event = new BuzzerEvent();
            event.setEventId(UUID.randomUUID().toString());
            event.setEventSequence(seq);
            event.setCompetitionId(comp.getId());
            event.setRoundId(round.getId());
            event.setCycleNumber(round.getCycleNumber());
            event.setUserId(userId);
            event.setParticipantName(user.getFullName());
            event.setStudentId(profile.getStudentId());
            event.setDepartment(profile.getDepartment());
            event.setIdempotencyKey(req.idempotencyKey().trim());
            event.setServerEpochSeconds(receivedAt.epochSeconds());
            event.setServerNanos(receivedAt.nanos());
            event.setServerTimestampIso(receivedAt.isoString());
            event.setServerTimestampDisplay(receivedAt.displayString());
            event.setClientEventTimeMs(req.clientEventTimeMs());
            event.setClientMonotonicMs(req.clientMonotonicMs());
            event.setWsSessionId(wsSessionId);
            event.setClientIp(clientIp);
            event.setUserAgent(userAgent != null && userAgent.length() > 250 ? userAgent.substring(0, 250) : userAgent);
            event.setProcessingNode(instanceId);

            if (rejectionReason != null) {
                event.setAcceptanceStatus(AcceptanceStatus.REJECTED);
                event.setRejectionReason(rejectionReason);
                event.setRoundPressSequence(null);
                event.setAcceptedUniqueKey(null);
                event = eventRepository.save(event);

                pStatus.setRejectedPressCount(pStatus.getRejectedPressCount() + 1);
                buzzerStatusRepository.save(pStatus);

                return new PressOutcome(
                        new BuzzerPressResponse(
                                false,
                                false,
                                humanRejectionMessage(rejectionReason),
                                rejectionReason,
                                pStatus.getBuzzerState(),
                                null,
                                BuzzerMapper.toEventDto(event)
                        ),
                        null,
                        false,
                        user.getEmail()
                );
            }

            // 4. ACCEPTED press!
            int roundSeq = maxRoundSeq + 1;
            event.setAcceptanceStatus(AcceptanceStatus.ACCEPTED);
            event.setRoundPressSequence(roundSeq);
            event.setAcceptedUniqueKey(round.getId() + ":" + round.getCycleNumber() + ":" + userId);
            event = eventRepository.save(event);

            pStatus.setHasPressedInCycle(true);
            pStatus.setBuzzerState(ParticipantBuzzerState.PRESSED);
            pStatus.setLastPressSequence(roundSeq);
            pStatus.setLastEventId(event.getEventId());
            pStatus.setLastServerEpochSeconds(receivedAt.epochSeconds());
            pStatus.setLastServerNanos(receivedAt.nanos());
            pStatus.setAcceptedPressCount(pStatus.getAcceptedPressCount() + 1);
            buzzerStatusRepository.save(pStatus);

            long newAcceptedCount = acceptedCount + 1;
            boolean shouldAutoLock =
                    (round.getBuzzerMode() == BuzzerMode.FIRST_PRESS_AUTO_LOCK && newAcceptedCount >= 1) ||
                    (round.getBuzzerMode() == BuzzerMode.MULTIPLE_PARTICIPANT && newAcceptedCount >= round.getMaxAcceptedPresses());

            GlobalBuzzerStateMessage updatedState = null;
            if (shouldAutoLock) {
                round.setBuzzerEnabled(false);
                round.setAutoLocked(true);
                round.setLastDisabledAt(Instant.now());
                round = roundRepository.save(round);

                buzzerStatusRepository.bulkUpdateUnblockedUnpressedState(round.getId(), ParticipantBuzzerState.DISABLED);

                auditService.recordAdminAction(userId, "SYSTEM_AUTO_LOCK", comp.getId(), round.getId(), userId,
                        AdminActionType.AUTO_LOCK_TRIGGERED,
                        "Auto-locked Round " + round.getRoundNumber() + " after press #" + roundSeq + " by " + user.getFullName()
                                + " (mode=" + round.getBuzzerMode() + ")");

                BuzzerEvent first = findFirstPress(round.getId(), round.getCycleNumber());
                updatedState = BuzzerMapper.toStateMessage(comp, round, newAcceptedCount, first);
            }

            return new PressOutcome(
                    new BuzzerPressResponse(
                            true,
                            false,
                            "BUZZER RECORDED — Position #" + roundSeq,
                            null,
                            ParticipantBuzzerState.PRESSED,
                            roundSeq,
                            BuzzerMapper.toEventDto(event)
                    ),
                    updatedState,
                    shouldAutoLock,
                    user.getEmail()
            );
        }));

        // 5. Post-commit real-time broadcasts (only if not idempotent replay)
        if (!outcome.response().duplicateIdempotentReplay()) {
            broadcaster.broadcast("/topic/buzzer/events", outcome.response().event());
            broadcaster.sendToUser(outcome.userEmail(), "/queue/notifications", Map.of(
                    "type", outcome.response().accepted() ? "PRESS_ACCEPTED" : "PRESS_REJECTED",
                    "accepted", outcome.response().accepted(),
                    "roundPressSequence", outcome.response().roundPressSequence() != null ? outcome.response().roundPressSequence() : 0,
                    "message", outcome.response().message(),
                    "event", outcome.response().event()
            ));
            broadcaster.broadcast("/topic/buzzer/participants", Map.of(
                    "type", outcome.response().accepted() ? "PRESSED" : "REJECTED_ATTEMPT",
                    "roundId", req.roundId(),
                    "userId", userId
            ));
            if (outcome.autoLockedTriggered() && outcome.updatedState() != null) {
                broadcastStateAndParticipants(outcome.updatedState(), "AUTO_LOCKED");
            }
        }

        return outcome.response();
    }

    // -------------------------------------------------------------------------
    // READ QUERIES: DASHBOARDS & LIVE TABLE
    // -------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public DashboardSummaryDto getAdminDashboardSummary(Long roundId) {
        Round round = resolveRound(roundId);
        Competition comp = round != null ? round.getCompetition() : findLatestCompetition();

        long totalReg = profileRepository.count();
        long approved = profileRepository.countByApprovalStatus(AccountStatus.APPROVED);
        long pending = profileRepository.countByApprovalStatus(AccountStatus.PENDING);

        long active = 0, blocked = 0, connected = 0, totalPresses = 0, accepted = 0, rejected = 0;
        List<BuzzerEventDto> sequence = List.of();
        BuzzerEventDto firstPress = null;

        if (round != null) {
            blocked = buzzerStatusRepository.countByRoundIdAndBlockedTrue(round.getId());
            active = Math.max(0, approved - blocked);
            connected = sessionRepository.countByRoundIdAndConnectionStatus(round.getId(), ConnectionStatus.CONNECTED);
            totalPresses = eventRepository.countByRoundId(round.getId());
            accepted = eventRepository.countByRoundIdAndAcceptanceStatus(round.getId(), AcceptanceStatus.ACCEPTED);
            rejected = eventRepository.countByRoundIdAndAcceptanceStatus(round.getId(), AcceptanceStatus.REJECTED);

            List<BuzzerEvent> seqEvents = eventRepository
                    .findByRoundIdAndCycleNumberAndAcceptanceStatusOrderByRoundPressSequenceAsc(
                            round.getId(), round.getCycleNumber(), AcceptanceStatus.ACCEPTED);
            sequence = seqEvents.stream().map(BuzzerMapper::toEventDto).toList();
            if (!sequence.isEmpty()) firstPress = sequence.get(0);
        } else {
            totalPresses = eventRepository.count();
            accepted = eventRepository.countByAcceptanceStatus(AcceptanceStatus.ACCEPTED);
            rejected = eventRepository.countByAcceptanceStatus(AcceptanceStatus.REJECTED);
        }

        long acceptedInCycle = sequence.size();
        BuzzerEvent firstEntity = round != null ? findFirstPress(round.getId(), round.getCycleNumber()) : null;
        GlobalBuzzerStateMessage state = BuzzerMapper.toStateMessage(comp, round, acceptedInCycle, firstEntity);

        return new DashboardSummaryDto(
                totalReg, approved, pending, active, blocked, connected,
                totalPresses, accepted, rejected, state, firstPress, sequence
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<ParticipantRowDto> getParticipantsTable(
            Long roundId,
            String search,
            String department,
            AccountStatus status,
            int page,
            int size,
            String sortBy,
            String sortDir) {

        Round round = resolveRound(roundId);
        Map<Long, ParticipantBuzzerStatus> statusMap = new HashMap<>();
        Map<Long, BuzzerSession> sessionMap = new HashMap<>();
        if (round != null) {
            for (ParticipantBuzzerStatus s : buzzerStatusRepository.findByRoundId(round.getId())) {
                statusMap.put(s.getUserId(), s);
            }
            for (BuzzerSession bs : sessionRepository.findByRoundId(round.getId())) {
                sessionMap.put(bs.getUserId(), bs);
            }
        }

        String sortField = switch (sortBy == null ? "" : sortBy) {
            case "name" -> "user.fullName";
            case "studentId" -> "studentId";
            case "department" -> "department";
            case "status" -> "approvalStatus";
            default -> "createdAt";
        };
        Sort.Direction dir = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(200, size)), Sort.by(dir, sortField));

        Page<ParticipantProfile> profiles = profileRepository.searchProfiles(
                search != null ? search.trim() : null,
                department != null ? department.trim() : null,
                status,
                pageable);

        List<ParticipantRowDto> rows = new ArrayList<>();
        int startSerial = page * size + 1;
        for (int i = 0; i < profiles.getContent().size(); i++) {
            ParticipantProfile p = profiles.getContent().get(i);
            User u = p.getUser();
            ParticipantBuzzerStatus bs = statusMap.get(u.getId());
            BuzzerSession sess = sessionMap.get(u.getId());

            ParticipantBuzzerState bState = bs != null ? bs.getBuzzerState() : ParticipantBuzzerState.DISABLED;
            boolean isBlocked = bs != null && bs.isBlocked();
            String tsDisplay = (bs != null && bs.getLastServerEpochSeconds() != null && bs.getLastServerNanos() != null)
                    ? PrecisionTimestamp.formatFromParts(bs.getLastServerEpochSeconds(), bs.getLastServerNanos())
                    : null;

            rows.add(new ParticipantRowDto(
                    startSerial + i,
                    u.getId(),
                    u.getFullName(),
                    u.getEmail(),
                    p.getStudentId(),
                    p.getCollege(),
                    p.getDepartment(),
                    p.getPhone(),
                    p.getYearOfStudy(),
                    p.getApprovalStatus(),
                    bState,
                    isBlocked,
                    bs != null && bs.isHasPressedInCycle(),
                    bs != null ? bs.getLastPressSequence() : null,
                    tsDisplay,
                    bs != null ? bs.getLastServerEpochSeconds() : null,
                    bs != null ? bs.getLastServerNanos() : null,
                    bs != null ? bs.getAcceptedPressCount() : 0,
                    bs != null ? bs.getRejectedPressCount() : 0,
                    sess != null ? sess.getConnectionStatus() : ConnectionStatus.DISCONNECTED
            ));
        }

        // Allow client-requested sort by press sequence inside page when requested
        if ("pressSequence".equals(sortBy)) {
            rows.sort((a, b) -> {
                int av = a.pressSequence() != null ? a.pressSequence() : Integer.MAX_VALUE;
                int bv = b.pressSequence() != null ? b.pressSequence() : Integer.MAX_VALUE;
                return dir == Sort.Direction.ASC ? Integer.compare(av, bv) : Integer.compare(bv, av);
            });
        }

        return new PageResponse<>(rows, profiles.getNumber(), profiles.getSize(), profiles.getTotalElements(), profiles.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ParticipantDashboardDto getParticipantDashboard(Long userId, Long roundId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        ParticipantProfile profile = profileRepository.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Participant profile not found"));

        Round round = resolveRound(roundId);
        Competition comp = round != null ? round.getCompetition() : findLatestCompetition();

        List<BuzzerEventDto> history = eventRepository
                .findByUserIdOrderByEventSequenceDesc(userId, PageRequest.of(0, 25))
                .getContent().stream().map(BuzzerMapper::toEventDto).toList();

        if (round == null) {
            return new ParticipantDashboardDto(
                    userId, user.getFullName(), profile.getStudentId(), profile.getCollege(), profile.getDepartment(),
                    profile.getApprovalStatus(),
                    comp != null ? comp.getId() : null, comp != null ? comp.getName() : null,
                    null, null, null, null,
                    BuzzerMode.FIRST_PRESS_AUTO_LOCK, 1, 1,
                    false, false, false, ParticipantBuzzerState.DISABLED,
                    null, null, null, null, null, 0,
                    ConnectionStatus.DISCONNECTED, history
            );
        }

        ParticipantBuzzerStatus bs = buzzerStatusRepository.findByRoundIdAndUserId(round.getId(), userId).orElse(null);
        CompetitionParticipant cp = compParticipantRepository.findByCompetitionIdAndUserId(comp.getId(), userId).orElse(null);
        BuzzerSession sess = sessionRepository.findByRoundIdAndUserId(round.getId(), userId).orElse(null);

        boolean blocked = (bs != null && bs.isBlocked()) || (cp != null && cp.isBlocked());
        boolean pressed = bs != null && bs.isHasPressedInCycle();
        ParticipantBuzzerState effectiveState;
        if (blocked) {
            effectiveState = ParticipantBuzzerState.BLOCKED;
        } else if (!round.isBuzzerEnabled() || round.getStatus() != RoundStatus.OPEN || round.isAutoLocked()
                || profile.getApprovalStatus() != AccountStatus.APPROVED) {
            effectiveState = ParticipantBuzzerState.DISABLED;
        } else if (pressed) {
            effectiveState = ParticipantBuzzerState.PRESSED;
        } else {
            effectiveState = ParticipantBuzzerState.ENABLED;
        }

        String tsDisplay = (bs != null && bs.getLastServerEpochSeconds() != null && bs.getLastServerNanos() != null)
                ? PrecisionTimestamp.formatFromParts(bs.getLastServerEpochSeconds(), bs.getLastServerNanos())
                : null;

        long acceptedInCycle = eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(
                round.getId(), round.getCycleNumber(), AcceptanceStatus.ACCEPTED);

        return new ParticipantDashboardDto(
                userId, user.getFullName(), profile.getStudentId(), profile.getCollege(), profile.getDepartment(),
                profile.getApprovalStatus(),
                comp.getId(), comp.getName(),
                round.getId(), round.getRoundNumber(), round.getName(), round.getStatus(),
                round.getBuzzerMode(), round.getMaxAcceptedPresses(), round.getCycleNumber(),
                round.isBuzzerEnabled(), round.isAutoLocked(), blocked, effectiveState,
                bs != null ? bs.getLastPressSequence() : null,
                tsDisplay,
                bs != null ? bs.getLastServerEpochSeconds() : null,
                bs != null ? bs.getLastServerNanos() : null,
                bs != null ? bs.getLastEventId() : null,
                acceptedInCycle,
                sess != null ? sess.getConnectionStatus() : ConnectionStatus.DISCONNECTED,
                history
        );
    }

    @Transactional
    public void recordConnectionStatus(Long userId, Long roundId, String wsSessionId, ConnectionStatus status, String ip, String userAgent) {
        Round round = resolveRound(roundId);
        if (round == null) return;
        BuzzerSession session = sessionRepository.findByRoundIdAndUserId(round.getId(), userId)
                .orElseGet(() -> {
                    BuzzerSession s = new BuzzerSession();
                    s.setCompetitionId(round.getCompetition().getId());
                    s.setRoundId(round.getId());
                    s.setUserId(userId);
                    return s;
                });
        boolean statusChanged = session.getId() == null || session.getConnectionStatus() != status;
        if (wsSessionId != null) session.setWsSessionId(wsSessionId);
        session.setConnectionStatus(status);
        if (ip != null) session.setClientIp(ip);
        if (userAgent != null) session.setUserAgent(userAgent.length() > 250 ? userAgent.substring(0, 250) : userAgent);
        Instant now = Instant.now();
        if (status == ConnectionStatus.CONNECTED) {
            if (statusChanged) session.setConnectedAt(now);
            session.setLastHeartbeatAt(now);
        } else {
            session.setDisconnectedAt(now);
        }
        sessionRepository.save(session);
        // Only broadcast when connection state genuinely flips (stops heartbeat broadcast storms)
        if (statusChanged) {
            broadcaster.broadcast("/topic/buzzer/participants", Map.of(
                    "type", "CONNECTION_" + status.name(),
                    "roundId", round.getId(),
                    "userId", userId
            ));
        }
    }

    @Transactional
    public void markSessionDisconnectedByWsId(String wsSessionId) {
        sessionRepository.findFirstByWsSessionId(wsSessionId).ifPresent(session -> {
            session.setConnectionStatus(ConnectionStatus.DISCONNECTED);
            session.setDisconnectedAt(Instant.now());
            sessionRepository.save(session);
            broadcaster.broadcast("/topic/buzzer/participants", Map.of(
                    "type", "CONNECTION_DISCONNECTED",
                    "roundId", session.getRoundId(),
                    "userId", session.getUserId()
            ));
        });
    }

    @Transactional(readOnly = true)
    public PageResponse<BuzzerEventDto> getEvents(Long roundId, Long userId, AcceptanceStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.max(1, Math.min(200, size)));
        Page<BuzzerEvent> events;
        if (roundId != null && userId != null) {
            events = eventRepository.findByRoundIdAndUserIdOrderByEventSequenceDesc(roundId, userId, pageable);
        } else if (roundId != null && status != null) {
            events = eventRepository.findByRoundIdAndAcceptanceStatusOrderByEventSequenceDesc(roundId, status, pageable);
        } else if (roundId != null) {
            events = eventRepository.findByRoundIdOrderByEventSequenceDesc(roundId, pageable);
        } else if (userId != null) {
            events = eventRepository.findByUserIdOrderByEventSequenceDesc(userId, pageable);
        } else {
            events = eventRepository.findAllByOrderByEventSequenceDesc(pageable);
        }
        return new PageResponse<>(
                events.getContent().stream().map(BuzzerMapper::toEventDto).toList(),
                events.getNumber(), events.getSize(), events.getTotalElements(), events.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<String> getDepartments() {
        return profileRepository.findDistinctDepartments();
    }

    // -------------------------------------------------------------------------
    // HELPERS & DISTRIBUTED LOCKING
    // -------------------------------------------------------------------------

    private void broadcastStateAndParticipants(GlobalBuzzerStateMessage state, String reason) {
        broadcaster.broadcast("/topic/buzzer/state", state);
        broadcaster.broadcast("/topic/buzzer/round", state);
        broadcaster.broadcast("/topic/buzzer/participants", Map.of(
                "type", reason,
                "roundId", state.roundId() != null ? state.roundId() : 0
        ));
    }

    private Round resolveRound(Long roundId) {
        if (roundId != null) {
            return roundRepository.findById(roundId).orElse(null);
        }
        List<Competition> comps = competitionRepository.findAllByOrderByCreatedAtDesc();
        for (Competition c : comps) {
            if (c.getActiveRoundId() != null) {
                Optional<Round> r = roundRepository.findById(c.getActiveRoundId());
                if (r.isPresent()) return r.get();
            }
            List<Round> rounds = roundRepository.findByCompetitionIdOrderByRoundNumberAsc(c.getId());
            if (!rounds.isEmpty()) return rounds.get(rounds.size() - 1);
        }
        return null;
    }

    private Competition findLatestCompetition() {
        List<Competition> comps = competitionRepository.findAllByOrderByCreatedAtDesc();
        return comps.isEmpty() ? null : comps.get(0);
    }

    private BuzzerEvent findFirstPress(Long roundId, int cycle) {
        List<BuzzerEvent> list = eventRepository
                .findByRoundIdAndCycleNumberAndAcceptanceStatusOrderByRoundPressSequenceAsc(
                        roundId, cycle, AcceptanceStatus.ACCEPTED);
        return list.isEmpty() ? null : list.get(0);
    }

    private String humanRejectionMessage(String reason) {
        return switch (reason) {
            case "REGISTRATION_NOT_APPROVED" -> "Your registration is pending administrator approval.";
            case "COMPETITION_NOT_ACTIVE" -> "Competition is not currently active.";
            case "PARTICIPANT_BLOCKED" -> "PARTICIPANT BLOCKED — Contact the administrator.";
            case "ROUND_NOT_OPEN" -> "This round is not currently open.";
            case "ROUND_AUTO_LOCKED" -> "Buzzer automatically locked after reaching maximum accepted presses.";
            case "BUZZER_DISABLED" -> "BUZZER CLOSED — Wait for administrator activation.";
            case "DUPLICATE_PRESS_IN_ROUND" -> "You already have an accepted press recorded in this round.";
            case "MAX_PRESSES_REACHED" -> "Maximum accepted presses for this round have been reached.";
            default -> "Buzzer press rejected: " + reason;
        };
    }

    private <T> T withRoundLock(Long roundId, Supplier<T> action) {
        ReentrantLock localLock = roundLocks.computeIfAbsent(roundId, k -> new ReentrantLock(true));
        String redisKey = "buzzerx:lock:round:" + roundId;
        String token = UUID.randomUUID().toString();
        boolean acquiredLocal = false;
        boolean acquiredRedis = false;

        try {
            acquiredLocal = localLock.tryLock(15, TimeUnit.SECONDS);
            if (!acquiredLocal) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ROUND_BUSY", "Round is busy processing concurrent requests");
            }
            if (redisEnabled) {
                StringRedisTemplate redis = redisProvider.getIfAvailable();
                if (redis != null) {
                    long deadline = System.currentTimeMillis() + 10_000L;
                    while (System.currentTimeMillis() < deadline) {
                        Boolean ok = redis.opsForValue().setIfAbsent(redisKey, token, Duration.ofSeconds(10));
                        if (Boolean.TRUE.equals(ok)) {
                            acquiredRedis = true;
                            break;
                        }
                        Thread.sleep(5);
                    }
                    if (!acquiredRedis) {
                        log.warn("Could not acquire Redis distributed lock for round {}; proceeding with local lock & DB constraints", roundId);
                    }
                }
            }
            return action.get();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "INTERRUPTED", "Operation interrupted");
        } finally {
            if (acquiredRedis) {
                try {
                    StringRedisTemplate redis = redisProvider.getIfAvailable();
                    if (redis != null) {
                        redis.execute(UNLOCK_SCRIPT, Collections.singletonList(redisKey), token);
                    }
                } catch (Exception e) {
                    log.debug("Redis lock release warning: {}", e.getMessage());
                }
            }
            if (acquiredLocal) {
                localLock.unlock();
            }
        }
    }
}
