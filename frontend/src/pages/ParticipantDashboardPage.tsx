import { useCallback, useEffect, useRef, useState } from 'react';
import { LogOut, Zap, CheckCircle2, Ban, Clock, Volume2, VolumeX, ShieldAlert } from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useWebSocket } from '../hooks/useWebSocket';
import {
  BuzzerEventDto, BuzzerPressResponse, Competition, GlobalBuzzerState, ParticipantDashboard, Round,
} from '../types';
import { ConnectionBadge, formatBuzzerMode, RoundStatusBadge } from '../components/StatusBadges';

let sharedAudioCtx: AudioContext | null = null;
function getAudioContext(): AudioContext | null {
  try {
    if (!sharedAudioCtx) {
      const Ctx = window.AudioContext || (window as any).webkitAudioContext;
      if (Ctx) sharedAudioCtx = new Ctx();
    }
    if (sharedAudioCtx && sharedAudioCtx.state === 'suspended') {
      sharedAudioCtx.resume().catch(() => {});
    }
    return sharedAudioCtx;
  } catch {
    return null;
  }
}

function playTone(freq: number, durationSec: number, type: OscillatorType = 'triangle', volume = 0.14) {
  try {
    const ctx = getAudioContext();
    if (!ctx) return;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = type;
    osc.frequency.value = freq;
    gain.gain.setValueAtTime(volume, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + durationSec);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + durationSec);
  } catch {
    // AudioContext blocked or unavailable
  }
}

function playClickSound() {
  playTone(580, 0.06, 'sine', 0.1);
}

function playBuzzerBeep(success: boolean) {
  if (success) {
    playTone(880, 0.18, 'triangle', 0.16);
  } else {
    playTone(220, 0.22, 'sawtooth', 0.12);
  }
}

function playEnableChime() {
  playTone(660, 0.09, 'sine', 0.09);
}

function generateIdempotencyKey(): string {
  if (crypto.randomUUID) return crypto.randomUUID();
  return `${Date.now()}-${Math.random().toString(36).slice(2, 12)}`;
}

export function ParticipantDashboardPage() {
  const { user, token, logout } = useAuth();
  const [competitions, setCompetitions] = useState<Competition[]>([]);
  const [rounds, setRounds] = useState<Round[]>([]);
  const [selectedRoundId, setSelectedRoundId] = useState<number | null>(null);
  const [dashboard, setDashboard] = useState<ParticipantDashboard | null>(null);
  const [pending, setPending] = useState(false);
  const [pressFlash, setPressFlash] = useState(false);
  const [banner, setBanner] = useState<{ type: 'success' | 'error' | 'info'; text: string } | null>(null);
  const [soundEnabled, setSoundEnabled] = useState(true);
  const selectedRoundIdRef = useRef<number | null>(null);
  selectedRoundIdRef.current = selectedRoundId;

  const loadDashboard = useCallback(async (roundId?: number | null) => {
    try {
      const { data } = await api.get<ParticipantDashboard>('/buzzer/dashboard', {
        params: roundId ? { roundId } : undefined,
      });
      setDashboard(data);
      if (data.roundId && !roundId) {
        setSelectedRoundId(data.roundId);
      }
    } catch {
      // handled softly
    }
  }, []);

  const loadCompetitions = useCallback(async () => {
    try {
      const { data } = await api.get<Competition[]>('/competitions');
      setCompetitions(data);
      if (data.length > 0) {
        const comp = data[0];
        const rRes = await api.get<Round[]>(`/competitions/${comp.id}/rounds`);
        setRounds(rRes.data);
      }
    } catch {
      // ignore
    }
  }, []);

  useEffect(() => {
    loadCompetitions();
    loadDashboard();
  }, [loadCompetitions, loadDashboard]);

  // Apply pushed GlobalBuzzerState immediately with ZERO HTTP round-trip!
  const applyLiveState = useCallback((state: GlobalBuzzerState) => {
    if (!state || typeof state.buzzerEnabled !== 'boolean') return;
    setDashboard((prev) => {
      if (!prev) {
        loadDashboard(state.roundId ?? selectedRoundIdRef.current);
        return prev;
      }
      // If a brand new round was activated and student isn't locked onto a different one
      const isSameRound = !prev.roundId || !state.roundId || prev.roundId === state.roundId;
      if (!isSameRound) {
        // Still switch smoothly when admin opens/enables a round
        if (state.buzzerEnabled && state.roundId) {
          setSelectedRoundId(state.roundId);
        } else {
          return prev;
        }
      }

      const cycleChanged = prev.roundId === state.roundId && state.cycleNumber !== prev.cycleNumber;
      const wasEnabled = prev.buzzerState === 'ENABLED';
      const roundActive = state.buzzerEnabled && state.roundStatus === 'OPEN' && !state.autoLocked;
      const alreadyPressedInCycle =
        !cycleChanged && prev.roundId === state.roundId && (prev.myPressSequence != null || prev.buzzerState === 'PRESSED');

      let nextState = prev.buzzerState;
      if (prev.blocked) {
        nextState = 'BLOCKED';
      } else if (!roundActive || prev.registrationStatus !== 'APPROVED') {
        // Always close the buzzer immediately when admin clicks STOP BUZZER / auto-locks / closes round
        nextState = 'DISABLED';
      } else if (alreadyPressedInCycle) {
        nextState = 'PRESSED';
      } else {
        nextState = 'ENABLED';
      }

      const shouldResetView = cycleChanged || prev.roundId !== state.roundId || !roundActive;

      if (!wasEnabled && nextState === 'ENABLED' && soundEnabled) {
        playEnableChime();
      }
      if (shouldResetView && (prev.globalBuzzerEnabled || prev.myPressSequence != null || cycleChanged)) {
        setBanner(null);
      }

      return {
        ...prev,
        competitionId: state.competitionId ?? prev.competitionId,
        competitionName: state.competitionName ?? prev.competitionName,
        roundId: state.roundId ?? prev.roundId,
        roundNumber: state.roundNumber ?? prev.roundNumber,
        roundName: state.roundName ?? prev.roundName,
        roundStatus: state.roundStatus ?? prev.roundStatus,
        buzzerMode: state.buzzerMode ?? prev.buzzerMode,
        maxAcceptedPresses: state.maxAcceptedPresses ?? prev.maxAcceptedPresses,
        cycleNumber: state.cycleNumber ?? prev.cycleNumber,
        globalBuzzerEnabled: state.buzzerEnabled,
        autoLocked: state.autoLocked,
        acceptedCountInCycle: state.acceptedCountInCycle ?? prev.acceptedCountInCycle,
        buzzerState: nextState,
        // Immediately clear previous press UI on STOP BUZZER or RESET ROUND (history table still preserved!)
        myPressSequence: shouldResetView ? null : prev.myPressSequence,
        myPressTimestampDisplay: shouldResetView ? null : prev.myPressTimestampDisplay,
        myLastEventId: shouldResetView ? null : prev.myLastEventId,
      };
    });
  }, [loadDashboard, soundEnabled]);

  const { connected } = useWebSocket({
    token,
    isAdmin: false,
    activeRoundId: dashboard?.roundId ?? selectedRoundId,
    onStateChange: applyLiveState,
    onRoundChange: (msg) => {
      if (msg && typeof msg.buzzerEnabled === 'boolean') {
        applyLiveState(msg);
      } else {
        loadCompetitions();
      }
    },
    onParticipantChange: (msg) => {
      // Only refetch when admin explicitly changes THIS student's status
      if (
        msg?.userId === user?.id &&
        (msg.type === 'BLOCKED' || msg.type === 'ENABLED' || msg.type === 'APPROVED' || msg.type === 'REJECTED')
      ) {
        loadDashboard(selectedRoundIdRef.current);
      }
    },
    onNotification: (note) => {
      if (!note) return;
      if (note.type === 'PRESS_ACCEPTED') {
        setBanner({ type: 'success', text: note.message });
      } else if (note.type === 'PRESS_REJECTED' || note.type === 'PARTICIPANT_BLOCKED') {
        setBanner({ type: 'error', text: note.message });
        if (note.type === 'PARTICIPANT_BLOCKED') {
          setDashboard((prev) => (prev ? { ...prev, blocked: true, buzzerState: 'BLOCKED' } : prev));
        }
      } else if (note.type === 'PARTICIPANT_ENABLED') {
        setBanner({ type: 'info', text: note.message });
        setDashboard((prev) =>
          prev
            ? {
                ...prev,
                blocked: false,
                buzzerState: note.buzzerState || (prev.globalBuzzerEnabled ? 'ENABLED' : 'DISABLED'),
              }
            : prev
        );
      } else if (note.message) {
        setBanner({ type: 'info', text: note.message });
      }
    },
  });

  const handleSelectRound = async (roundId: number) => {
    setSelectedRoundId(roundId);
    setBanner(null);
    await loadDashboard(roundId);
  };

  const handlePressBuzzer = async () => {
    if (!dashboard?.roundId || pending) return;
    if (dashboard.buzzerState !== 'ENABLED') return;

    // Instant tactile, visual, and audio reaction BEFORE network round-trip!
    setPressFlash(true);
    window.setTimeout(() => setPressFlash(false), 180);
    if (soundEnabled) playClickSound();
    if (typeof navigator !== 'undefined' && navigator.vibrate) {
      navigator.vibrate(45);
    }

    setPending(true);
    setBanner(null);
    try {
      const { data } = await api.post<BuzzerPressResponse>('/buzzer/press', {
        roundId: dashboard.roundId,
        idempotencyKey: generateIdempotencyKey(),
        clientEventTimeMs: Date.now(),
        clientMonotonicMs: typeof performance !== 'undefined' ? performance.now() : undefined,
      });

      if (data.accepted) {
        if (soundEnabled) playBuzzerBeep(true);
        setBanner({ type: 'success', text: data.message });
      } else {
        if (soundEnabled) playBuzzerBeep(false);
        setBanner({ type: 'error', text: data.message });
      }

      // Apply authoritative press result directly in memory (zero extra HTTP refetch!)
      const ev: BuzzerEventDto | undefined = data.event;
      setDashboard((prev) => {
        if (!prev) return prev;
        const alreadyInHistory = ev && prev.recentHistory.some((h) => h.eventId === ev.eventId);
        return {
          ...prev,
          buzzerState: data.currentBuzzerState,
          myPressSequence: data.accepted ? data.roundPressSequence ?? prev.myPressSequence : prev.myPressSequence,
          myPressTimestampDisplay: data.accepted && ev ? ev.serverTimestampDisplay : prev.myPressTimestampDisplay,
          myLastEventId: data.accepted && ev ? ev.eventId : prev.myLastEventId,
          recentHistory: ev && !alreadyInHistory ? [ev, ...prev.recentHistory].slice(0, 25) : prev.recentHistory,
        };
      });
    } catch (err: any) {
      if (soundEnabled) playBuzzerBeep(false);
      setBanner({ type: 'error', text: err.response?.data?.message || 'Unable to submit buzzer press.' });
      await loadDashboard(dashboard.roundId);
    } finally {
      setPending(false);
    }
  };

  const effectiveState = pending ? 'PENDING' : dashboard?.buzzerState || 'DISABLED';

  return (
    <div className="min-h-screen flex flex-col">
      {/* Top Bar */}
      <header className="border-b border-navy-800 bg-navy-900/80 backdrop-blur sticky top-0 z-20">
        <div className="max-w-5xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-red-500 to-rose-700 flex items-center justify-center shadow-lg shadow-red-600/20">
              <Zap className="w-5 h-5 text-white" />
            </div>
            <div>
              <div className="font-extrabold text-white leading-tight">
                Buzzer<span className="text-red-500">X</span>
              </div>
              <div className="text-[11px] text-slate-400">Participant Arena</div>
            </div>
          </div>

          <div className="flex items-center gap-3">
            <ConnectionBadge status={connected} />
            <button
              onClick={() => setSoundEnabled((s) => !s)}
              title={soundEnabled ? 'Mute sound' : 'Unmute sound'}
              className="p-2 rounded-lg bg-navy-800 border border-navy-700 text-slate-300 hover:text-white"
            >
              {soundEnabled ? <Volume2 className="w-4 h-4" /> : <VolumeX className="w-4 h-4" />}
            </button>
            <button
              onClick={logout}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-navy-800 hover:bg-navy-700 border border-navy-700 text-xs font-medium text-slate-200"
            >
              <LogOut className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">Logout</span>
            </button>
          </div>
        </div>
      </header>

      <main className="flex-1 max-w-5xl w-full mx-auto px-4 sm:px-6 py-6 space-y-6">
        {/* Identity & Active Round Card */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
          <div className="md:col-span-2 bg-navy-900/80 border border-navy-700 rounded-2xl p-5 flex flex-wrap items-center justify-between gap-4">
            <div>
              <div className="text-xs uppercase tracking-wider text-slate-400 font-semibold">Participant</div>
              <div className="text-xl font-bold text-white mt-0.5">{dashboard?.fullName || user?.fullName}</div>
              <div className="flex flex-wrap items-center gap-3 mt-1.5 text-xs text-slate-300">
                <span className="font-mono px-2 py-0.5 rounded bg-navy-800 border border-navy-700">
                  {dashboard?.studentId || user?.studentId}
                </span>
                {(dashboard?.college || user?.college) && (
                  <span className="text-blue-300">{dashboard?.college || user?.college}</span>
                )}
                <span>{dashboard?.department || user?.department}</span>
              </div>
            </div>
            <div className="text-right">
              <div className="text-[11px] uppercase tracking-wider text-slate-400">Registration</div>
              <span className={`inline-block mt-1 px-3 py-1 rounded-full text-xs font-bold border ${
                dashboard?.registrationStatus === 'APPROVED'
                  ? 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30'
                  : dashboard?.registrationStatus === 'REJECTED'
                  ? 'bg-rose-500/15 text-rose-400 border-rose-500/30'
                  : 'bg-amber-500/15 text-amber-300 border-amber-500/30'
              }`}>
                {dashboard?.registrationStatus || user?.accountStatus}
              </span>
            </div>
          </div>

          <div className="bg-navy-900/80 border border-navy-700 rounded-2xl p-5 flex flex-col justify-between">
            <div className="flex items-center justify-between">
              <span className="text-xs uppercase tracking-wider text-slate-400 font-semibold">Current Round</span>
              <RoundStatusBadge status={dashboard?.roundStatus} />
            </div>
            <div className="mt-2">
              <div className="text-lg font-bold text-white truncate">
                {dashboard?.roundName ? `R${dashboard.roundNumber}: ${dashboard.roundName}` : 'No Active Round'}
              </div>
              <div className="text-xs text-slate-400 mt-1">
                {dashboard?.competitionName || 'Waiting for competition'} · {formatBuzzerMode(dashboard?.buzzerMode || 'FIRST_PRESS_AUTO_LOCK')}
              </div>
            </div>
          </div>
        </div>

        {/* Round Selector if multiple */}
        {rounds.length > 1 && (
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-xs text-slate-400 font-semibold mr-1">Rounds ({competitions[0]?.name}):</span>
            {rounds.map((r) => (
              <button
                key={r.id}
                onClick={() => handleSelectRound(r.id)}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition ${
                  (selectedRoundId ?? dashboard?.roundId) === r.id
                    ? 'bg-red-600/20 border-red-500/60 text-red-200'
                    : 'bg-navy-900 border-navy-700 text-slate-400 hover:text-white'
                }`}
              >
                R{r.roundNumber}: {r.name}
              </button>
            ))}
          </div>
        )}

        {/* Pending Approval Warning */}
        {dashboard?.registrationStatus === 'PENDING' && (
          <div className="flex items-center gap-3 p-4 rounded-xl bg-amber-500/10 border border-amber-500/30 text-amber-200 text-sm">
            <ShieldAlert className="w-5 h-5 text-amber-400 shrink-0" />
            <span>Your registration is awaiting administrator approval. The buzzer will unlock once approved and enabled.</span>
          </div>
        )}

        {/* Feedback Banner */}
        {banner && (
          <div className={`p-4 rounded-xl border text-sm font-semibold text-center ${
            banner.type === 'success'
              ? 'bg-emerald-500/15 border-emerald-500/40 text-emerald-300'
              : banner.type === 'error'
              ? 'bg-rose-500/15 border-rose-500/40 text-rose-300'
              : 'bg-blue-500/15 border-blue-500/40 text-blue-200'
          }`}>
            {banner.text}
          </div>
        )}

        {/* Giant Central Buzzer Arena */}
        <div className="bg-navy-900/70 border border-navy-700 rounded-3xl p-8 sm:p-12 flex flex-col items-center justify-center relative overflow-hidden">
          <div className="text-xs uppercase tracking-[0.2em] text-slate-400 font-semibold mb-6">
            {dashboard?.roundId ? `Cycle #${dashboard.cycleNumber} · Server-Authoritative Mode` : 'Standing By'}
          </div>

          <button
            type="button"
            onClick={handlePressBuzzer}
            disabled={effectiveState !== 'ENABLED'}
            aria-label="Press Buzzer"
            className={`relative w-60 h-60 sm:w-72 sm:h-72 rounded-full flex flex-col items-center justify-center text-center transition-transform duration-75 select-none font-extrabold tracking-wider border-8 ${
              pressFlash ? 'scale-90 brightness-125' : ''
            } ${
              effectiveState === 'ENABLED'
                ? 'bg-gradient-to-b from-red-500 via-red-600 to-rose-800 border-red-400/70 text-white cursor-pointer active:scale-90 animate-pulse-red hover:brightness-110'
                : effectiveState === 'PRESSED'
                ? 'bg-gradient-to-b from-emerald-500 to-emerald-800 border-emerald-400/70 text-white cursor-default shadow-[0_0_60px_rgba(16,185,129,0.45)]'
                : effectiveState === 'PENDING'
                ? 'bg-gradient-to-b from-amber-500 to-amber-700 border-amber-300/70 text-white cursor-wait shadow-[0_0_45px_rgba(245,158,11,0.4)]'
                : effectiveState === 'BLOCKED'
                ? 'bg-gradient-to-b from-rose-950 to-slate-900 border-rose-700/70 text-rose-300 cursor-not-allowed'
                : 'bg-gradient-to-b from-slate-700 to-slate-800 border-slate-600 text-slate-300 cursor-not-allowed shadow-inner'
            }`}
          >
            {effectiveState === 'ENABLED' && (
              <>
                <Zap className="w-12 h-12 mb-2 drop-shadow" />
                <span className="text-2xl sm:text-3xl leading-tight">PRESS<br />BUZZER</span>
              </>
            )}
            {effectiveState === 'PRESSED' && (
              <>
                <CheckCircle2 className="w-12 h-12 mb-2" />
                <span className="text-xl sm:text-2xl leading-tight">BUZZER<br />RECORDED</span>
                {dashboard?.myPressSequence && (
                  <span className="mt-2 px-3 py-0.5 rounded-full bg-black/30 text-sm font-mono">
                    #{dashboard.myPressSequence}
                  </span>
                )}
              </>
            )}
            {effectiveState === 'PENDING' && (
              <>
                <div className="w-10 h-10 border-4 border-white/30 border-t-white rounded-full animate-spin mb-3" />
                <span className="text-xl">SUBMITTING</span>
              </>
            )}
            {effectiveState === 'BLOCKED' && (
              <>
                <Ban className="w-12 h-12 mb-2 text-rose-400" />
                <span className="text-lg sm:text-xl leading-tight px-4">PARTICIPANT<br />BLOCKED</span>
              </>
            )}
            {effectiveState === 'DISABLED' && (
              <>
                <span className="text-xl sm:text-2xl leading-tight px-4">BUZZER<br />CLOSED</span>
                <span className="text-[11px] font-medium text-slate-400 mt-2 tracking-normal">
                  Wait for admin activation
                </span>
              </>
            )}
          </button>

          {/* Accepted Timestamp Confirmation */}
          {dashboard?.myPressTimestampDisplay && effectiveState === 'PRESSED' && (
            <div className="mt-8 px-5 py-3 rounded-xl bg-navy-950/90 border border-emerald-500/30 text-center">
              <div className="text-[11px] uppercase tracking-wider text-slate-400">Official Server Receive Timestamp (UTC)</div>
              <div className="font-mono text-base sm:text-lg font-bold text-emerald-400 mt-0.5">
                {dashboard.myPressTimestampDisplay}
              </div>
              <div className="text-[11px] text-slate-400 mt-1">
                Position <strong className="text-white">#{dashboard.myPressSequence}</strong> · Event ID:{' '}
                <span className="font-mono">{dashboard.myLastEventId?.slice(0, 12)}...</span>
              </div>
            </div>
          )}
        </div>

        {/* Personal Buzzer History */}
        <div className="bg-navy-900/80 border border-navy-700 rounded-2xl overflow-hidden">
          <div className="px-5 py-4 border-b border-navy-700 flex items-center gap-2">
            <Clock className="w-4 h-4 text-slate-400" />
            <h2 className="text-sm font-bold text-white">My Buzzer History</h2>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-navy-950/60 text-xs uppercase tracking-wider text-slate-400">
                <tr>
                  <th className="text-left px-5 py-3">Event Seq</th>
                  <th className="text-left px-4 py-3">Round</th>
                  <th className="text-left px-4 py-3">Status</th>
                  <th className="text-left px-4 py-3">Position</th>
                  <th className="text-left px-4 py-3">Reason</th>
                  <th className="text-left px-5 py-3">Server Timestamp (UTC)</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-navy-800">
                {(!dashboard?.recentHistory || dashboard.recentHistory.length === 0) ? (
                  <tr>
                    <td colSpan={6} className="px-5 py-8 text-center text-slate-500">
                      No buzzer presses recorded yet.
                    </td>
                  </tr>
                ) : (
                  dashboard.recentHistory.map((ev) => (
                    <tr key={ev.eventId} className="hover:bg-navy-800/40">
                      <td className="px-5 py-3 font-mono text-xs text-slate-300">#{ev.eventSequence}</td>
                      <td className="px-4 py-3 text-xs text-slate-300">R{ev.roundId} · C{ev.cycleNumber}</td>
                      <td className="px-4 py-3">
                        <span className={`px-2 py-0.5 rounded-full text-[11px] font-semibold ${
                          ev.acceptanceStatus === 'ACCEPTED'
                            ? 'bg-emerald-500/15 text-emerald-400'
                            : 'bg-rose-500/15 text-rose-400'
                        }`}>
                          {ev.acceptanceStatus}
                        </span>
                      </td>
                      <td className="px-4 py-3 font-mono text-xs text-white">
                        {ev.roundPressSequence ? `#${ev.roundPressSequence}` : '—'}
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-400">{ev.rejectionReason || '—'}</td>
                      <td className="px-5 py-3 font-mono text-xs text-emerald-300">{ev.serverTimestampDisplay}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      </main>
    </div>
  );
}
