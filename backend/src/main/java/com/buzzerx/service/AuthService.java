package com.buzzerx.service;

import com.buzzerx.dto.AuthDtos.*;
import com.buzzerx.entity.*;
import com.buzzerx.exception.ApiException;
import com.buzzerx.repository.*;
import com.buzzerx.security.CustomUserDetails;
import com.buzzerx.security.JwtTokenProvider;
import com.buzzerx.websocket.RealtimeBroadcaster;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final ParticipantProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final AuditService auditService;
    private final CompetitionService competitionService;
    private final RealtimeBroadcaster broadcaster;
    private final boolean autoApproveParticipants;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            ParticipantProfileRepository profileRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtTokenProvider jwtTokenProvider,
            AuditService auditService,
            CompetitionService competitionService,
            RealtimeBroadcaster broadcaster,
            @Value("${app.registration.auto-approve:true}") boolean autoApproveParticipants) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
        this.auditService = auditService;
        this.competitionService = competitionService;
        this.broadcaster = broadcaster;
        this.autoApproveParticipants = autoApproveParticipants;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req, String clientIp) {
        String email = req.email().trim().toLowerCase();
        String studentId = req.studentId().trim().toUpperCase();

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS", "An account with this email already exists");
        }
        if (profileRepository.existsByStudentIdIgnoreCase(studentId)) {
            throw new ApiException(HttpStatus.CONFLICT, "STUDENT_ID_EXISTS", "This Student ID is already registered");
        }

        Role participantRole = roleRepository.findByName(RoleName.ROLE_PARTICIPANT)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ROLE_MISSING", "Participant role not configured"));

        AccountStatus initialStatus = autoApproveParticipants ? AccountStatus.APPROVED : AccountStatus.PENDING;

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName().trim());
        user.setRole(participantRole);
        user.setAccountStatus(initialStatus);
        user.setEnabled(true);
        user = userRepository.save(user);

        ParticipantProfile profile = new ParticipantProfile();
        profile.setUser(user);
        profile.setStudentId(studentId);
        profile.setCollege(req.college() != null && !req.college().isBlank() ? req.college().trim() : null);
        profile.setDepartment(req.department().trim());
        profile.setPhone(req.phone() != null ? req.phone().trim() : null);
        profile.setYearOfStudy(req.yearOfStudy() != null ? req.yearOfStudy().trim() : null);
        profile.setApprovalStatus(initialStatus);
        if (autoApproveParticipants) {
            profile.setApprovedAt(Instant.now());
        }
        profileRepository.save(profile);

        if (autoApproveParticipants) {
            competitionService.enrollParticipantInActiveCompetitions(user);
        }

        auditService.logActivity(user.getId(), user.getEmail(), participantRole.getName().name(),
                autoApproveParticipants ? "PARTICIPANT_AUTO_APPROVED" : "PARTICIPANT_REGISTERED",
                "USER", String.valueOf(user.getId()),
                "Participant registered with Student ID " + studentId + " (" + profile.getDepartment() + ")"
                        + (autoApproveParticipants ? " [AUTO-APPROVED]" : " [PENDING]"), clientIp);

        broadcaster.broadcast("/topic/buzzer/participants", Map.of(
                "type", autoApproveParticipants ? "REGISTERED_APPROVED" : "REGISTERED_PENDING",
                "userId", user.getId()
        ));

        CustomUserDetails details = new CustomUserDetails(user);
        String token = jwtTokenProvider.generateToken(details);
        return new AuthResponse(token, "Bearer", jwtTokenProvider.getExpirationMs(), buildUserInfo(user, profile));
    }

    public AuthResponse login(LoginRequest req, String clientIp) {
        String email = req.email().trim().toLowerCase();
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, req.password()));
        CustomUserDetails details = (CustomUserDetails) auth.getPrincipal();

        User user = userRepository.findById(details.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "Account not found"));
        ParticipantProfile profile = profileRepository.findByUserId(user.getId()).orElse(null);

        auditService.logActivity(user.getId(), user.getEmail(), user.getRole().getName().name(),
                "USER_LOGIN", "USER", String.valueOf(user.getId()), "User logged in", clientIp);

        String token = jwtTokenProvider.generateToken(details);
        return new AuthResponse(token, "Bearer", jwtTokenProvider.getExpirationMs(), buildUserInfo(user, profile));
    }

    public UserInfo getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        ParticipantProfile profile = profileRepository.findByUserId(userId).orElse(null);
        return buildUserInfo(user, profile);
    }

    private UserInfo buildUserInfo(User user, ParticipantProfile profile) {
        return new UserInfo(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole().getName().name(),
                user.getAccountStatus().name(),
                profile != null ? profile.getStudentId() : null,
                profile != null ? profile.getCollege() : null,
                profile != null ? profile.getDepartment() : null,
                profile != null ? profile.getPhone() : null,
                profile != null ? profile.getYearOfStudy() : null
        );
    }
}
