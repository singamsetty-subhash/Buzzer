package com.buzzerx.service;

import com.buzzerx.dto.CompetitionDtos.*;
import com.buzzerx.entity.*;
import com.buzzerx.exception.ApiException;
import com.buzzerx.repository.*;
import com.buzzerx.websocket.RealtimeBroadcaster;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class CompetitionService {
    private final CompetitionRepository competitionRepository;
    private final RoundRepository roundRepository;
    private final CompetitionParticipantRepository compParticipantRepository;
    private final ParticipantProfileRepository profileRepository;
    private final ParticipantBuzzerStatusRepository buzzerStatusRepository;
    private final BuzzerEventRepository eventRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final RealtimeBroadcaster broadcaster;

    public CompetitionService(
            CompetitionRepository competitionRepository,
            RoundRepository roundRepository,
            CompetitionParticipantRepository compParticipantRepository,
            ParticipantProfileRepository profileRepository,
            ParticipantBuzzerStatusRepository buzzerStatusRepository,
            BuzzerEventRepository eventRepository,
            UserRepository userRepository,
            AuditService auditService,
            RealtimeBroadcaster broadcaster) {
        this.competitionRepository = competitionRepository;
        this.roundRepository = roundRepository;
        this.compParticipantRepository = compParticipantRepository;
        this.profileRepository = profileRepository;
        this.buzzerStatusRepository = buzzerStatusRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.broadcaster = broadcaster;
    }

    @Transactional
    public CompetitionResponse createCompetition(CreateCompetitionRequest req, Long adminId, String adminName) {
        String code = req.code().trim().toUpperCase();
        if (competitionRepository.existsByCodeIgnoreCase(code)) {
            throw new ApiException(HttpStatus.CONFLICT, "CODE_EXISTS", "Competition code already exists");
        }
        User admin = userRepository.findById(adminId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADMIN_NOT_FOUND", "Admin user not found"));

        Competition comp = new Competition();
        comp.setName(req.name().trim());
        comp.setCode(code);
        comp.setDescription(req.description());
        comp.setStatus(CompetitionStatus.ACTIVE);
        comp.setDefaultBuzzerMode(req.defaultBuzzerMode() != null ? req.defaultBuzzerMode() : BuzzerMode.FIRST_PRESS_AUTO_LOCK);
        comp.setDefaultMaxWinners(req.defaultMaxWinners() != null ? req.defaultMaxWinners() : 1);
        comp.setCreatedBy(admin);
        comp = competitionRepository.save(comp);

        // Automatically enroll all already-approved participants so admin can run immediately
        List<ParticipantProfile> approved = profileRepository.findByApprovalStatus(AccountStatus.APPROVED);
        for (ParticipantProfile p : approved) {
            enrollIfAbsent(comp, p.getUser());
        }

        auditService.recordAdminAction(adminId, adminName, comp.getId(), null, null,
                AdminActionType.CREATE_COMPETITION, "Created competition " + comp.getName() + " (" + code + ")");

        return BuzzerMapper.toCompetitionResponse(comp, approved.size(), 0);
    }

    @Transactional
    public CompetitionResponse updateCompetition(Long compId, UpdateCompetitionRequest req, Long adminId, String adminName) {
        Competition comp = getCompetitionOrThrow(compId);
        if (req.name() != null && !req.name().isBlank()) comp.setName(req.name().trim());
        if (req.description() != null) comp.setDescription(req.description());
        if (req.status() != null) comp.setStatus(req.status());
        if (req.defaultBuzzerMode() != null) comp.setDefaultBuzzerMode(req.defaultBuzzerMode());
        if (req.defaultMaxWinners() != null) comp.setDefaultMaxWinners(req.defaultMaxWinners());
        if (req.activeRoundId() != null) {
            Round round = roundRepository.findById(req.activeRoundId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ROUND_NOT_FOUND", "Round not found"));
            if (!round.getCompetition().getId().equals(comp.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ROUND_MISMATCH", "Round does not belong to this competition");
            }
            comp.setActiveRoundId(round.getId());
        }
        comp = competitionRepository.save(comp);

        auditService.recordAdminAction(adminId, adminName, comp.getId(), comp.getActiveRoundId(), null,
                AdminActionType.UPDATE_COMPETITION, "Updated competition " + comp.getName() + " status=" + comp.getStatus());

        return toCompetitionResponse(comp);
    }

    @Transactional(readOnly = true)
    public List<CompetitionResponse> listAllCompetitions() {
        return competitionRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toCompetitionResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CompetitionResponse> listActiveCompetitionsForParticipant() {
        return competitionRepository.findByStatusInOrderByCreatedAtDesc(List.of(CompetitionStatus.ACTIVE))
                .stream()
                .map(this::toCompetitionResponse)
                .toList();
    }

    @Transactional
    public RoundResponse createRound(Long compId, CreateRoundRequest req, Long adminId, String adminName) {
        Competition comp = getCompetitionOrThrow(compId);
        int nextNum = roundRepository.findMaxRoundNumber(compId) + 1;

        Round round = new Round();
        round.setCompetition(comp);
        round.setRoundNumber(nextNum);
        round.setName(req.name().trim());
        round.setDescription(req.description());
        round.setStatus(RoundStatus.PENDING);
        round.setBuzzerMode(req.buzzerMode() != null ? req.buzzerMode() : comp.getDefaultBuzzerMode());
        int maxWinners = req.maxAcceptedPresses() != null ? req.maxAcceptedPresses() : comp.getDefaultMaxWinners();
        if (round.getBuzzerMode() == BuzzerMode.FIRST_PRESS_AUTO_LOCK) {
            maxWinners = 1;
        }
        round.setMaxAcceptedPresses(Math.max(1, maxWinners));
        round.setBuzzerEnabled(false);
        round.setAutoLocked(false);
        round.setCycleNumber(1);
        round = roundRepository.save(round);

        if (comp.getActiveRoundId() == null) {
            comp.setActiveRoundId(round.getId());
            competitionRepository.save(comp);
        }

        // Seed participant buzzer status rows for enrolled participants
        List<CompetitionParticipant> enrolled = compParticipantRepository.findByCompetitionId(compId);
        for (CompetitionParticipant cp : enrolled) {
            ensureBuzzerStatus(compId, round.getId(), cp.getUser().getId(), cp.isBlocked());
        }

        auditService.recordAdminAction(adminId, adminName, compId, round.getId(), null,
                AdminActionType.CREATE_ROUND, "Created Round " + nextNum + ": " + round.getName() + " (" + round.getBuzzerMode() + ")");

        RoundResponse dto = toRoundResponse(round);
        broadcaster.broadcast("/topic/buzzer/round", dto);
        return dto;
    }

    @Transactional(readOnly = true)
    public List<RoundResponse> listRounds(Long compId) {
        return roundRepository.findByCompetitionIdOrderByRoundNumberAsc(compId).stream()
                .map(this::toRoundResponse)
                .toList();
    }

    @Transactional
    public RoundResponse openRound(Long roundId, Long adminId, String adminName) {
        Round round = getRoundOrThrow(roundId);
        Competition comp = round.getCompetition();
        round.setStatus(RoundStatus.OPEN);
        round.setOpenedAt(Instant.now());
        round.setClosedAt(null);
        // Opening a round keeps buzzers DISABLED until explicit ENABLE ALL
        round.setBuzzerEnabled(false);
        round.setAutoLocked(false);
        round = roundRepository.save(round);

        comp.setStatus(CompetitionStatus.ACTIVE);
        comp.setActiveRoundId(round.getId());
        competitionRepository.save(comp);

        // Sync enrolled participants into round buzzer statuses
        for (ParticipantProfile p : profileRepository.findByApprovalStatus(AccountStatus.APPROVED)) {
            CompetitionParticipant cp = enrollIfAbsent(comp, p.getUser());
            ensureBuzzerStatus(comp.getId(), round.getId(), p.getUser().getId(), cp.isBlocked());
        }

        auditService.recordAdminAction(adminId, adminName, comp.getId(), round.getId(), null,
                AdminActionType.OPEN_ROUND, "Opened Round " + round.getRoundNumber() + ": " + round.getName());

        RoundResponse dto = toRoundResponse(round);
        broadcaster.broadcast("/topic/buzzer/round", dto);
        broadcaster.broadcast("/topic/buzzer/state", BuzzerMapper.toStateMessage(comp, round,
                eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(round.getId(), round.getCycleNumber(), AcceptanceStatus.ACCEPTED),
                findFirstPress(round.getId(), round.getCycleNumber())));
        return dto;
    }

    @Transactional
    public RoundResponse closeRound(Long roundId, Long adminId, String adminName) {
        Round round = getRoundOrThrow(roundId);
        round.setStatus(RoundStatus.CLOSED);
        round.setBuzzerEnabled(false);
        round.setClosedAt(Instant.now());
        round.setLastDisabledAt(Instant.now());
        round = roundRepository.save(round);

        buzzerStatusRepository.bulkUpdateUnblockedUnpressedState(round.getId(), ParticipantBuzzerState.DISABLED);

        auditService.recordAdminAction(adminId, adminName, round.getCompetition().getId(), round.getId(), null,
                AdminActionType.CLOSE_ROUND, "Closed Round " + round.getRoundNumber() + ": " + round.getName());

        RoundResponse dto = toRoundResponse(round);
        broadcaster.broadcast("/topic/buzzer/round", dto);
        broadcaster.broadcast("/topic/buzzer/state", BuzzerMapper.toStateMessage(round.getCompetition(), round,
                eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(round.getId(), round.getCycleNumber(), AcceptanceStatus.ACCEPTED),
                findFirstPress(round.getId(), round.getCycleNumber())));
        return dto;
    }

    @Transactional
    public RoundResponse updateRoundMode(Long roundId, UpdateRoundModeRequest req, Long adminId, String adminName) {
        Round round = getRoundOrThrow(roundId);
        round.setBuzzerMode(req.buzzerMode());
        if (req.buzzerMode() == BuzzerMode.FIRST_PRESS_AUTO_LOCK) {
            round.setMaxAcceptedPresses(1);
        } else if (req.maxAcceptedPresses() != null) {
            round.setMaxAcceptedPresses(Math.max(1, req.maxAcceptedPresses()));
        } else if (req.buzzerMode() == BuzzerMode.MULTIPLE_PARTICIPANT && round.getMaxAcceptedPresses() < 2) {
            round.setMaxAcceptedPresses(3);
        }
        round = roundRepository.save(round);

        auditService.recordAdminAction(adminId, adminName, round.getCompetition().getId(), round.getId(), null,
                AdminActionType.UPDATE_ROUND_MODE, "Updated mode to " + round.getBuzzerMode() + " (max=" + round.getMaxAcceptedPresses() + ")");

        RoundResponse dto = toRoundResponse(round);
        broadcaster.broadcast("/topic/buzzer/round", dto);
        broadcaster.broadcast("/topic/buzzer/state", BuzzerMapper.toStateMessage(round.getCompetition(), round,
                eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(round.getId(), round.getCycleNumber(), AcceptanceStatus.ACCEPTED),
                findFirstPress(round.getId(), round.getCycleNumber())));
        return dto;
    }

    @Transactional
    public void enrollParticipantInActiveCompetitions(User user) {
        List<Competition> active = competitionRepository.findAllByOrderByCreatedAtDesc();
        for (Competition comp : active) {
            if (comp.getStatus() == CompetitionStatus.ACTIVE || comp.getStatus() == CompetitionStatus.DRAFT) {
                CompetitionParticipant cp = enrollIfAbsent(comp, user);
                for (Round r : roundRepository.findByCompetitionIdOrderByRoundNumberAsc(comp.getId())) {
                    ensureBuzzerStatus(comp.getId(), r.getId(), user.getId(), cp.isBlocked());
                }
            }
        }
    }

    public CompetitionParticipant enrollIfAbsent(Competition comp, User user) {
        return compParticipantRepository.findByCompetitionIdAndUserId(comp.getId(), user.getId())
                .orElseGet(() -> {
                    CompetitionParticipant cp = new CompetitionParticipant();
                    cp.setCompetition(comp);
                    cp.setUser(user);
                    cp.setEnrollmentStatus(AccountStatus.APPROVED);
                    cp.setBlocked(false);
                    return compParticipantRepository.save(cp);
                });
    }

    public ParticipantBuzzerStatus ensureBuzzerStatus(Long compId, Long roundId, Long userId, boolean blocked) {
        return buzzerStatusRepository.findByRoundIdAndUserId(roundId, userId)
                .orElseGet(() -> {
                    ParticipantBuzzerStatus s = new ParticipantBuzzerStatus();
                    s.setCompetitionId(compId);
                    s.setRoundId(roundId);
                    s.setUserId(userId);
                    s.setBlocked(blocked);
                    s.setBuzzerState(blocked ? ParticipantBuzzerState.BLOCKED : ParticipantBuzzerState.DISABLED);
                    return buzzerStatusRepository.save(s);
                });
    }

    public Competition getCompetitionOrThrow(Long id) {
        return competitionRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMPETITION_NOT_FOUND", "Competition not found"));
    }

    public Round getRoundOrThrow(Long id) {
        return roundRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ROUND_NOT_FOUND", "Round not found"));
    }

    public CompetitionResponse toCompetitionResponse(Competition c) {
        long participants = compParticipantRepository.countByCompetitionId(c.getId());
        long rounds = roundRepository.findByCompetitionIdOrderByRoundNumberAsc(c.getId()).size();
        return BuzzerMapper.toCompetitionResponse(c, participants, rounds);
    }

    public RoundResponse toRoundResponse(Round r) {
        long acceptedInCycle = eventRepository.countByRoundIdAndCycleNumberAndAcceptanceStatus(
                r.getId(), r.getCycleNumber(), AcceptanceStatus.ACCEPTED);
        long totalAccepted = eventRepository.countByRoundIdAndAcceptanceStatus(r.getId(), AcceptanceStatus.ACCEPTED);
        long totalRejected = eventRepository.countByRoundIdAndAcceptanceStatus(r.getId(), AcceptanceStatus.REJECTED);
        return BuzzerMapper.toRoundResponse(r, acceptedInCycle, totalAccepted, totalRejected);
    }

    private BuzzerEvent findFirstPress(Long roundId, int cycle) {
        List<BuzzerEvent> list = eventRepository
                .findByRoundIdAndCycleNumberAndAcceptanceStatusOrderByRoundPressSequenceAsc(
                        roundId, cycle, AcceptanceStatus.ACCEPTED);
        return list.isEmpty() ? null : list.get(0);
    }
}
