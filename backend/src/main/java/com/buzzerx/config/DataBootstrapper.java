package com.buzzerx.config;

import com.buzzerx.entity.AccountStatus;
import com.buzzerx.entity.ParticipantProfile;
import com.buzzerx.entity.Role;
import com.buzzerx.entity.RoleName;
import com.buzzerx.entity.User;
import com.buzzerx.repository.ParticipantProfileRepository;
import com.buzzerx.repository.RoleRepository;
import com.buzzerx.repository.UserRepository;
import com.buzzerx.service.CompetitionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Ensures required roles and the initial administrator account exist.
 * Intentionally does NOT seed fake participants or hardcoded event results.
 */
@Component
public class DataBootstrapper implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataBootstrapper.class);

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final ParticipantProfileRepository profileRepository;
    private final CompetitionService competitionService;
    private final PasswordEncoder passwordEncoder;
    private final boolean bootstrapEnabled;
    private final boolean autoApproveParticipants;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminName;

    public DataBootstrapper(
            RoleRepository roleRepository,
            UserRepository userRepository,
            ParticipantProfileRepository profileRepository,
            CompetitionService competitionService,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.enabled:true}") boolean bootstrapEnabled,
            @Value("${app.registration.auto-approve:true}") boolean autoApproveParticipants,
            @Value("${app.bootstrap.admin-email}") String adminEmail,
            @Value("${app.bootstrap.admin-password}") String adminPassword,
            @Value("${app.bootstrap.admin-name:System Administrator}") String adminName) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.competitionService = competitionService;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapEnabled = bootstrapEnabled;
        this.autoApproveParticipants = autoApproveParticipants;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.adminName = adminName;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Role adminRole = roleRepository.findByName(RoleName.ROLE_ADMIN)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_ADMIN, "System administrator")));
        roleRepository.findByName(RoleName.ROLE_PARTICIPANT)
                .orElseGet(() -> roleRepository.save(new Role(RoleName.ROLE_PARTICIPANT, "Registered participant")));

        if (bootstrapEnabled) {
            userRepository.findByEmailIgnoreCase(adminEmail).ifPresentOrElse(existing -> {
                existing.setPasswordHash(passwordEncoder.encode(adminPassword));
                existing.setRole(adminRole);
                existing.setAccountStatus(AccountStatus.APPROVED);
                existing.setEnabled(true);
                userRepository.save(existing);
                log.info("Updated bootstrapped BuzzerX administrator account: {}", adminEmail);
            }, () -> {
                User admin = new User();
                admin.setEmail(adminEmail.toLowerCase());
                admin.setFullName(adminName);
                admin.setPasswordHash(passwordEncoder.encode(adminPassword));
                admin.setRole(adminRole);
                admin.setAccountStatus(AccountStatus.APPROVED);
                admin.setEnabled(true);
                userRepository.save(admin);
                log.info("Bootstrapped initial BuzzerX administrator account: {}", adminEmail);
            });
        }

        if (autoApproveParticipants) {
            List<ParticipantProfile> pending = profileRepository.findByApprovalStatus(AccountStatus.PENDING);
            for (ParticipantProfile p : pending) {
                User u = p.getUser();
                u.setAccountStatus(AccountStatus.APPROVED);
                u.setEnabled(true);
                userRepository.save(u);
                p.setApprovalStatus(AccountStatus.APPROVED);
                p.setApprovedAt(Instant.now());
                profileRepository.save(p);
                competitionService.enrollParticipantInActiveCompetitions(u);
            }
            if (!pending.isEmpty()) {
                log.info("Auto-approved {} previously pending participant(s).", pending.size());
            }
        }
    }
}
