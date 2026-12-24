package com.buzzerx;

import com.buzzerx.dto.AuthDtos.*;
import com.buzzerx.dto.BuzzerDtos.*;
import com.buzzerx.dto.CompetitionDtos.*;
import com.buzzerx.entity.*;
import com.buzzerx.repository.BuzzerEventRepository;
import com.buzzerx.repository.RoundRepository;
import com.buzzerx.service.AnalyticsExportService;
import com.buzzerx.service.AuthService;
import com.buzzerx.service.BuzzerEngineService;
import com.buzzerx.service.CompetitionService;
import com.buzzerx.util.PrecisionTimestamp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BuzzerXIntegrationTest {

    @Autowired private AuthService authService;
    @Autowired private CompetitionService competitionService;
    @Autowired private BuzzerEngineService buzzerEngineService;
    @Autowired private AnalyticsExportService analyticsExportService;
    @Autowired private BuzzerEventRepository eventRepository;
    @Autowired private RoundRepository roundRepository;
    @Autowired private MockMvc mockMvc;

    private AuthResponse adminLogin() {
        return authService.login(new LoginRequest("admin@buzzerx.test", "Admin@Test123!"), "127.0.0.1");
    }

    private AuthResponse registerAndApprove(String tag, Long adminId) {
        AuthResponse reg = authService.register(new RegisterRequest(
                "Student " + tag,
                tag + "@buzzerx.test",
                "Student@123!",
                "SID-" + tag,
                "BuzzerX College",
                "Computer Science",
                "9999900000",
                "3rd Year"
        ), "127.0.0.1");
        buzzerEngineService.approveParticipant(reg.user().id(), adminId, "Test Admin");
        return reg;
    }

    @Test
    void testEndToEndFlowControlsModesExportsAndSecurity() throws Exception {
        AuthResponse admin = adminLogin();
        Long adminId = admin.user().id();

        // 1. Register pending student & verify unauthorized access to admin endpoints
        String tag = UUID.randomUUID().toString().substring(0, 8);
        AuthResponse pending = authService.register(new RegisterRequest(
                "Pending User", "pending-" + tag + "@buzzerx.test", "Student@123!",
                "PEND-" + tag, "BuzzerX College", "ECE", null, "2nd Year"
        ), "127.0.0.1");

        // Participant MUST be denied from admin endpoint
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + pending.token()))
                .andExpect(status().isForbidden());

        // Unauthenticated request MUST be denied
        mockMvc.perform(post("/api/admin/rounds/1/buzzer/enable-all"))
                .andExpect(status().isForbidden());

        // Admin creates competition & round (Mode 2: First-Press Auto-Lock)
        CompetitionResponse comp = competitionService.createCompetition(new CreateCompetitionRequest(
                "Finals " + tag, "FIN" + tag.toUpperCase(), "Test competition",
                BuzzerMode.FIRST_PRESS_AUTO_LOCK, 1
        ), adminId, "Test Admin");

        RoundResponse round = competitionService.createRound(comp.id(), new CreateRoundRequest(
                "Round One", "Auto-lock test", BuzzerMode.FIRST_PRESS_AUTO_LOCK, 1
        ), adminId, "Test Admin");

        // Pending participant press MUST be rejected
        BuzzerPressResponse pendingPress = buzzerEngineService.processPress(
                pending.user().id(),
                new BuzzerPressRequest(round.id(), "idem-pend-1", System.currentTimeMillis(), 1.0),
                "127.0.0.1", "JUnit");
        assertThat(pendingPress.accepted()).isFalse();
        assertThat(pendingPress.rejectionReason()).isEqualTo("REGISTRATION_NOT_APPROVED");

        // Approve two participants
        AuthResponse p1 = registerAndApprove("p1-" + tag, adminId);
        AuthResponse p2 = registerAndApprove("p2-" + tag, adminId);
        AuthResponse p3 = registerAndApprove("p3-" + tag, adminId);

        // Disabled buzzer press MUST be rejected
        BuzzerPressResponse closedPress = buzzerEngineService.processPress(
                p1.user().id(),
                new BuzzerPressRequest(round.id(), "idem-closed-1", System.currentTimeMillis(), 2.0),
                "127.0.0.1", "JUnit");
        assertThat(closedPress.accepted()).isFalse();
        assertThat(closedPress.rejectionReason()).isEqualTo("ROUND_NOT_OPEN");

        // Enable all buzzers
        GlobalBuzzerStateMessage enabled = buzzerEngineService.enableAllBuzzers(round.id(), adminId, "Test Admin");
        assertThat(enabled.buzzerEnabled()).isTrue();

        // Block p3 individually -> must be rejected even when global buzzer is enabled
        buzzerEngineService.blockParticipant(round.id(), p3.user().id(), "Rule violation", adminId, "Test Admin");
        BuzzerPressResponse blockedPress = buzzerEngineService.processPress(
                p3.user().id(),
                new BuzzerPressRequest(round.id(), "idem-blk-1", System.currentTimeMillis(), 3.0),
                "127.0.0.1", "JUnit");
        assertThat(blockedPress.accepted()).isFalse();
        assertThat(blockedPress.rejectionReason()).isEqualTo("PARTICIPANT_BLOCKED");

        // First accepted press (p1) auto-locks the round!
        BuzzerPressResponse first = buzzerEngineService.processPress(
                p1.user().id(),
                new BuzzerPressRequest(round.id(), "idem-win-1", System.currentTimeMillis(), 4.0),
                "127.0.0.1", "JUnit");
        assertThat(first.accepted()).isTrue();
        assertThat(first.roundPressSequence()).isEqualTo(1);
        assertThat(first.event().serverTimestampDisplay()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{9}");

        // Idempotency replay returns same event without duplicating
        BuzzerPressResponse replay = buzzerEngineService.processPress(
                p1.user().id(),
                new BuzzerPressRequest(round.id(), "idem-win-1", System.currentTimeMillis(), 4.0),
                "127.0.0.1", "JUnit");
        assertThat(replay.duplicateIdempotentReplay()).isTrue();
        assertThat(replay.event().eventId()).isEqualTo(first.event().eventId());

        // Second participant press MUST be rejected due to auto-lock
        BuzzerPressResponse lockedOut = buzzerEngineService.processPress(
                p2.user().id(),
                new BuzzerPressRequest(round.id(), "idem-late-1", System.currentTimeMillis(), 5.0),
                "127.0.0.1", "JUnit");
        assertThat(lockedOut.accepted()).isFalse();
        assertThat(lockedOut.rejectionReason()).isEqualTo("ROUND_AUTO_LOCKED");

        // Reset round -> historical records preserved, cycle incremented, buzzer remains DISABLED
        long eventsBeforeReset = eventRepository.countByRoundId(round.id());
        GlobalBuzzerStateMessage afterReset = buzzerEngineService.resetRound(round.id(), adminId, "Test Admin");
        assertThat(afterReset.buzzerEnabled()).isFalse();
        assertThat(afterReset.cycleNumber()).isEqualTo(2);
        assertThat(eventRepository.countByRoundId(round.id())).isEqualTo(eventsBeforeReset);

        // Switch to Mode 3 (Multiple Participant, max = 2), re-enable p3, enable all
        competitionService.updateRoundMode(round.id(), new UpdateRoundModeRequest(BuzzerMode.MULTIPLE_PARTICIPANT, 2), adminId, "Test Admin");
        buzzerEngineService.enableParticipant(round.id(), p3.user().id(), adminId, "Test Admin");
        buzzerEngineService.enableAllBuzzers(round.id(), adminId, "Test Admin");

        BuzzerPressResponse m1 = buzzerEngineService.processPress(p2.user().id(), new BuzzerPressRequest(round.id(), "m-1", null, null), "127.0.0.1", "JUnit");
        // Duplicate press by same participant in same cycle MUST be rejected
        BuzzerPressResponse dup = buzzerEngineService.processPress(p2.user().id(), new BuzzerPressRequest(round.id(), "m-dup", null, null), "127.0.0.1", "JUnit");
        BuzzerPressResponse m2 = buzzerEngineService.processPress(p3.user().id(), new BuzzerPressRequest(round.id(), "m-2", null, null), "127.0.0.1", "JUnit");
        BuzzerPressResponse m3 = buzzerEngineService.processPress(p1.user().id(), new BuzzerPressRequest(round.id(), "m-3", null, null), "127.0.0.1", "JUnit");

        assertThat(m1.accepted()).isTrue();
        assertThat(m1.roundPressSequence()).isEqualTo(1);
        assertThat(dup.accepted()).isFalse();
        assertThat(dup.rejectionReason()).isEqualTo("DUPLICATE_PRESS_IN_ROUND");
        assertThat(m2.accepted()).isTrue();
        assertThat(m2.roundPressSequence()).isEqualTo(2);
        assertThat(m3.accepted()).isFalse();
        assertThat(m3.rejectionReason()).isEqualTo("ROUND_AUTO_LOCKED");

        // Exports: CSV, Excel, PDF
        byte[] csv = analyticsExportService.exportCsv(round.id());
        byte[] xlsx = analyticsExportService.exportExcel(round.id());
        byte[] pdf = analyticsExportService.exportPdf(round.id());
        assertThat(new String(csv)).contains("ServerTimestampUTC", ("SID-p1-" + tag).toUpperCase());
        assertThat(xlsx.length).isGreaterThan(500);
        assertThat(pdf.length).isGreaterThan(500);

        // Admin disable all works via MockMvc
        mockMvc.perform(post("/api/admin/rounds/" + round.id() + "/buzzer/disable-all")
                        .header("Authorization", "Bearer " + admin.token())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        assertThat(roundRepository.findById(round.id()).orElseThrow().isBuzzerEnabled()).isFalse();

        // Precision timestamp sanity
        PrecisionTimestamp ts = PrecisionTimestamp.now();
        assertThat(ts.displayString()).hasSize(29);
        assertThat(PrecisionTimestamp.formatNanosPadded(42)).isEqualTo("000000042");
    }

    @Test
    void testSimultaneous500ParticipantRaceOrdering() throws Exception {
        final int count = 500;
        AuthResponse admin = adminLogin();
        Long adminId = admin.user().id();
        String tag = UUID.randomUUID().toString().substring(0, 6);

        CompetitionResponse comp = competitionService.createCompetition(new CreateCompetitionRequest(
                "Load Race " + tag, "LR" + tag.toUpperCase(), "500 concurrent participants",
                BuzzerMode.MANUAL_CONTROL, count
        ), adminId, "Test Admin");
        RoundResponse round = competitionService.createRound(comp.id(), new CreateRoundRequest(
                "500 Race Round", "Manual mode stress test", BuzzerMode.MANUAL_CONTROL, count
        ), adminId, "Test Admin");

        List<Long> userIds = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            AuthResponse r = registerAndApprove("r500-" + tag + "-" + i, adminId);
            userIds.add(r.user().id());
        }

        buzzerEngineService.enableAllBuzzers(round.id(), adminId, "Test Admin");

        ExecutorService pool = Executors.newFixedThreadPool(64);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<BuzzerPressResponse>> futures = new ArrayList<>(count);
        AtomicInteger errors = new AtomicInteger(0);

        for (int i = 0; i < count; i++) {
            final Long uid = userIds.get(i);
            final String idem = "race-" + tag + "-" + i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    return buzzerEngineService.processPress(
                            uid,
                            new BuzzerPressRequest(round.id(), idem, System.currentTimeMillis(), 0.0),
                            "127.0.0.1", "LoadTest");
                } catch (Exception e) {
                    errors.incrementAndGet();
                    throw e;
                }
            }));
        }

        ready.await(30, TimeUnit.SECONDS);
        go.countDown();

        Set<Integer> roundSeqs = new HashSet<>();
        Set<Long> globalSeqs = new HashSet<>();
        int accepted = 0;
        for (Future<BuzzerPressResponse> f : futures) {
            BuzzerPressResponse resp = f.get(60, TimeUnit.SECONDS);
            assertThat(resp.accepted()).isTrue();
            accepted++;
            roundSeqs.add(resp.roundPressSequence());
            globalSeqs.add(resp.event().eventSequence());
        }
        pool.shutdown();

        assertThat(errors.get()).isZero();
        assertThat(accepted).isEqualTo(count);
        assertThat(roundSeqs).hasSize(count);
        assertThat(globalSeqs).hasSize(count);
        assertThat(Collections.min(roundSeqs)).isEqualTo(1);
        assertThat(Collections.max(roundSeqs)).isEqualTo(count);
    }

    @Test
    void testFirstPressAutoLockUnderHighConcurrencyAllowsExactlyOneWinner() throws Exception {
        final int count = 50;
        AuthResponse admin = adminLogin();
        Long adminId = admin.user().id();
        String tag = UUID.randomUUID().toString().substring(0, 6);

        CompetitionResponse comp = competitionService.createCompetition(new CreateCompetitionRequest(
                "AutoLock Race " + tag, "AL" + tag.toUpperCase(), "Exact single winner test",
                BuzzerMode.FIRST_PRESS_AUTO_LOCK, 1
        ), adminId, "Test Admin");
        RoundResponse round = competitionService.createRound(comp.id(), new CreateRoundRequest(
                "Sudden Death", "Auto-lock concurrency", BuzzerMode.FIRST_PRESS_AUTO_LOCK, 1
        ), adminId, "Test Admin");

        List<Long> userIds = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            userIds.add(registerAndApprove("al-" + tag + "-" + i, adminId).user().id());
        }

        buzzerEngineService.enableAllBuzzers(round.id(), adminId, "Test Admin");

        ExecutorService pool = Executors.newFixedThreadPool(count);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<BuzzerPressResponse>> futures = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            final Long uid = userIds.get(i);
            final String idem = "al-idem-" + tag + "-" + i;
            futures.add(pool.submit(() -> {
                go.await();
                return buzzerEngineService.processPress(
                        uid, new BuzzerPressRequest(round.id(), idem, System.currentTimeMillis(), 0.0), "127.0.0.1", "Race");
            }));
        }
        go.countDown();

        int accepted = 0;
        int rejected = 0;
        for (Future<BuzzerPressResponse> f : futures) {
            if (f.get(30, TimeUnit.SECONDS).accepted()) accepted++;
            else rejected++;
        }
        pool.shutdown();

        assertThat(accepted).isEqualTo(1);
        assertThat(rejected).isEqualTo(count - 1);
        assertThat(roundRepository.findById(round.id()).orElseThrow().isAutoLocked()).isTrue();
    }
}
