import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Zap, LogOut, Power, PowerOff, RotateCcw, Users, Trophy, Activity, BarChart3,
  Clock, Search, CheckCircle, XCircle, Ban, ShieldCheck, History, ArrowUpDown, X, Trash2,
} from 'lucide-react';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useWebSocket } from '../hooks/useWebSocket';
import {
  AccountStatus, BuzzerEventDto, Competition, DashboardSummary, GlobalBuzzerState,
  PageResponse, ParticipantRow, Round,
} from '../types';
import {
  BuzzerStateBadge, ConnectionBadge, formatBuzzerMode, RegStatusBadge, RoundStatusBadge,
} from '../components/StatusBadges';
import { EventInspectorModal } from '../components/EventInspectorModal';
import { CompetitionsTab } from '../components/admin/CompetitionsTab';
import { AnalyticsTab } from '../components/admin/AnalyticsTab';
import { EventsTab } from '../components/admin/EventsTab';

type Tab = 'dashboard' | 'participants' | 'competitions' | 'events' | 'analytics';

export function AdminDashboardPage() {
  const { user, token, logout } = useAuth();
  const [tab, setTab] = useState<Tab>('dashboard');
  const [competitions, setCompetitions] = useState<Competition[]>([]);
  const [selectedCompId, setSelectedCompId] = useState<number | null>(null);
  const [rounds, setRounds] = useState<Round[]>([]);
  const [activeRoundId, setActiveRoundId] = useState<number | null>(null);
  const [summary, setSummary] = useState<DashboardSummary | null>(null);
  const [departments, setDepartments] = useState<string[]>([]);
  const [table, setTable] = useState<PageResponse<ParticipantRow>>({
    content: [], page: 0, size: 25, totalElements: 0, totalPages: 0,
  });

  // Table filters & sorting
  const [search, setSearch] = useState('');
  const [deptFilter, setDeptFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState<'' | AccountStatus>('');
  const [sortBy, setSortBy] = useState('createdAt');
  const [sortDir, setSortDir] = useState<'asc' | 'desc'>('desc');
  const [page, setPage] = useState(0);

  // Modals & UI feedback
  const [inspectedEvent, setInspectedEvent] = useState<BuzzerEventDto | null>(null);
  const [historyModal, setHistoryModal] = useState<{ participant: ParticipantRow; events: BuzzerEventDto[] } | null>(null);
  const [toast, setToast] = useState<{ text: string; isError?: boolean } | null>(null);
  const [busyControl, setBusyControl] = useState(false);
  const [refreshSignal, setRefreshSignal] = useState(0);
  const debounceTimerRef = useRef<number | null>(null);

  const showToast = useCallback((text: string, isError = false) => {
    setToast({ text, isError });
    window.setTimeout(() => setToast(null), 4000);
  }, []);

  const loadCompetitionsAndRounds = useCallback(async (keepCompId?: number | null) => {
    const { data: comps } = await api.get<Competition[]>('/admin/competitions');
    setCompetitions(comps);
    if (comps.length === 0) {
      setSelectedCompId(null);
      setRounds([]);
      return;
    }
    const compId = keepCompId && comps.some((c) => c.id === keepCompId) ? keepCompId : comps[0].id;
    setSelectedCompId(compId);
    const { data: rList } = await api.get<Round[]>(`/admin/competitions/${compId}/rounds`);
    setRounds(rList);
    if (rList.length > 0 && (!activeRoundId || !rList.some((r) => r.id === activeRoundId))) {
      const comp = comps.find((c) => c.id === compId);
      setActiveRoundId(comp?.activeRoundId && rList.some((r) => r.id === comp.activeRoundId)
        ? comp.activeRoundId
        : rList[rList.length - 1].id);
    }
  }, [activeRoundId]);

  const loadDashboard = useCallback(async (rId?: number | null) => {
    const targetRound = rId !== undefined ? rId : activeRoundId;
    const { data } = await api.get<DashboardSummary>('/admin/dashboard', {
      params: targetRound ? { roundId: targetRound } : undefined,
    });
    setSummary(data);
    if (data.currentState?.roundId && !targetRound) {
      setActiveRoundId(data.currentState.roundId);
    }
  }, [activeRoundId]);

  const loadParticipants = useCallback(async () => {
    const params: Record<string, any> = {
      page,
      size: 25,
      sortBy,
      sortDir,
    };
    if (activeRoundId) params.roundId = activeRoundId;
    if (search.trim()) params.search = search.trim();
    if (deptFilter) params.department = deptFilter;
    if (statusFilter) params.status = statusFilter;

    const [{ data: tableRes }, { data: depts }] = await Promise.all([
      api.get<PageResponse<ParticipantRow>>('/admin/participants', { params }),
      api.get<string[]>('/admin/departments'),
    ]);
    setTable(tableRes);
    setDepartments(depts);
  }, [activeRoundId, page, sortBy, sortDir, search, deptFilter, statusFilter]);

  const refreshAll = useCallback(async () => {
    await Promise.all([loadCompetitionsAndRounds(selectedCompId), loadDashboard(), loadParticipants()]);
    setRefreshSignal((s) => s + 1);
  }, [loadCompetitionsAndRounds, selectedCompId, loadDashboard, loadParticipants]);

  useEffect(() => {
    loadCompetitionsAndRounds();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    loadDashboard();
    loadParticipants();
  }, [loadDashboard, loadParticipants]);

  const scheduleTableRefresh = useCallback(() => {
    if (debounceTimerRef.current) window.clearTimeout(debounceTimerRef.current);
    debounceTimerRef.current = window.setTimeout(() => {
      loadParticipants();
      setRefreshSignal((s) => s + 1);
    }, 350);
  }, [loadParticipants]);

  useEffect(() => {
    return () => {
      if (debounceTimerRef.current) window.clearTimeout(debounceTimerRef.current);
    };
  }, []);

  const applyAdminState = useCallback((state: GlobalBuzzerState) => {
    if (!state || typeof state.buzzerEnabled !== 'boolean') return;
    setSummary((prev) => {
      if (!prev) return prev;
      const cycleChanged = prev.currentState?.roundId === state.roundId && state.cycleNumber !== prev.currentState?.cycleNumber;
      const startingFresh = state.buzzerEnabled && !prev.currentState?.buzzerEnabled;
      const clearLeaderboard = startingFresh || (cycleChanged && state.firstPress === null && state.acceptedCountInCycle === 0);
      return {
        ...prev,
        currentState: state,
        // Keep the just-finished cycle winners visible when clicking STOP BUZZER;
        // clear cleanly on RESET ROUND or when starting the next round!
        firstPress: clearLeaderboard ? null : state.firstPress ?? prev.firstPress,
        pressSequence: clearLeaderboard ? [] : prev.pressSequence,
      };
    });
    setRounds((prev) =>
      prev.map((r) =>
        r.id === state.roundId
          ? {
              ...r,
              buzzerEnabled: state.buzzerEnabled,
              autoLocked: state.autoLocked,
              cycleNumber: state.cycleNumber,
              resetCount: state.resetCount,
              status: state.roundStatus ?? r.status,
            }
          : r
      )
    );
  }, []);

  const { connected } = useWebSocket({
    token,
    isAdmin: true,
    activeRoundId,
    onStateChange: (state) => {
      applyAdminState(state);
      scheduleTableRefresh();
    },
    onRoundChange: (msg) => {
      if (msg && msg.type === 'ROUND_DELETED') {
        if (activeRoundId === msg.roundId) setActiveRoundId(null);
        loadCompetitionsAndRounds(selectedCompId);
        loadDashboard(null);
      } else if (msg && typeof msg.buzzerEnabled === 'boolean') {
        applyAdminState(msg);
      } else {
        loadCompetitionsAndRounds(selectedCompId);
      }
    },
    onParticipantChange: () => {
      scheduleTableRefresh();
    },
    onEvent: (ev: BuzzerEventDto) => {
      if (!ev || !ev.eventId) return;
      // Instant live leaderboard & counter update straight from WebSocket frame!
      setSummary((prev) => {
        if (!prev) return prev;
        if (ev.roundId && prev.currentState?.roundId && ev.roundId !== prev.currentState.roundId) return prev;
        const already = ev.acceptanceStatus === 'ACCEPTED' && prev.pressSequence.some((p) => p.eventId === ev.eventId);
        const nextSeq =
          ev.acceptanceStatus === 'ACCEPTED' && !already
            ? [...prev.pressSequence, ev].sort((a, b) => (a.roundPressSequence ?? 9999) - (b.roundPressSequence ?? 9999))
            : prev.pressSequence;
        return {
          ...prev,
          totalBuzzerPresses: prev.totalBuzzerPresses + 1,
          acceptedBuzzerPresses: prev.acceptedBuzzerPresses + (ev.acceptanceStatus === 'ACCEPTED' ? 1 : 0),
          rejectedBuzzerPresses: prev.rejectedBuzzerPresses + (ev.acceptanceStatus === 'REJECTED' ? 1 : 0),
          firstPress: prev.firstPress ?? (ev.acceptanceStatus === 'ACCEPTED' && ev.roundPressSequence === 1 ? ev : prev.firstPress),
          pressSequence: nextSeq,
        };
      });
      scheduleTableRefresh();
    },
  });

  const handleGlobalAction = async (action: 'enable-all' | 'disable-all' | 'reset') => {
    if (!activeRoundId) {
      showToast('Create and select a round first in Competitions & Rounds.', true);
      return;
    }
    setBusyControl(true);
    try {
      const { data } = await api.post<GlobalBuzzerState>(`/admin/rounds/${activeRoundId}/buzzer/${action}`);
      applyAdminState(data);
      scheduleTableRefresh();
      showToast(
        action === 'enable-all'
          ? 'BUZZER STARTED — All participants enabled!'
          : action === 'disable-all'
          ? 'BUZZER STOPPED — All buzzers closed.'
          : 'Round RESET — Buzzers kept stopped until started.'
      );
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Action failed', true);
    } finally {
      setBusyControl(false);
    }
  };

  const handleParticipantAction = async (url: string, label: string, body?: any) => {
    try {
      await api.post(url, body);
      await Promise.all([loadDashboard(), loadParticipants()]);
      showToast(label);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Action failed', true);
    }
  };

  const handleDeleteParticipant = async (row: ParticipantRow) => {
    if (!window.confirm(`Delete participant "${row.fullName}" (${row.studentId})?\n\nThis will permanently remove their account and buzzer records.`)) {
      return;
    }
    try {
      await api.delete(`/admin/participants/${row.userId}`);
      await Promise.all([loadDashboard(), loadParticipants()]);
      showToast(`Deleted participant "${row.fullName}"`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to delete participant', true);
    }
  };

  const openHistory = async (row: ParticipantRow) => {
    const { data } = await api.get<PageResponse<BuzzerEventDto>>(`/admin/participants/${row.userId}/history`, {
      params: { size: 50 },
    });
    setHistoryModal({ participant: row, events: data.content });
  };

  const toggleSort = (col: string) => {
    if (sortBy === col) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortBy(col);
      setSortDir('asc');
    }
  };

  const st = summary?.currentState;

  return (
    <div className="min-h-screen flex flex-col">
      {/* Top Navbar */}
      <header className="border-b border-navy-800 bg-navy-900/90 backdrop-blur sticky top-0 z-30">
        <div className="max-w-[1440px] mx-auto px-4 sm:px-6 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-6">
            <div className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-red-500 to-rose-700 flex items-center justify-center shadow-lg shadow-red-600/20">
                <Zap className="w-5 h-5 text-white" />
              </div>
              <div>
                <div className="font-extrabold text-white leading-tight text-base">
                  Buzzer<span className="text-red-500">X</span> <span className="text-xs font-semibold text-blue-400">ADMIN</span>
                </div>
                <div className="text-[10px] text-slate-400 uppercase tracking-wider">Command Console</div>
              </div>
            </div>

            <nav className="hidden md:flex items-center gap-1">
              <NavTab active={tab === 'dashboard'} onClick={() => setTab('dashboard')} icon={<Activity className="w-4 h-4" />} label="Live Control" />
              <NavTab active={tab === 'participants'} onClick={() => setTab('participants')} icon={<Users className="w-4 h-4" />} label="Participants" />
              <NavTab active={tab === 'competitions'} onClick={() => setTab('competitions')} icon={<Trophy className="w-4 h-4" />} label="Competitions & Rounds" />
              <NavTab active={tab === 'events'} onClick={() => setTab('events')} icon={<Clock className="w-4 h-4" />} label="Events & Timestamps" />
              <NavTab active={tab === 'analytics'} onClick={() => setTab('analytics')} icon={<BarChart3 className="w-4 h-4" />} label="Analytics & Reports" />
            </nav>
          </div>

          <div className="flex items-center gap-3">
            <ConnectionBadge status={connected} />
            <span className="hidden sm:inline text-xs text-slate-300">{user?.fullName}</span>
            <button
              onClick={logout}
              className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-navy-800 hover:bg-navy-700 border border-navy-700 text-xs font-medium text-slate-200"
            >
              <LogOut className="w-3.5 h-3.5" /> Logout
            </button>
          </div>
        </div>
        {/* Mobile Tabs */}
        <div className="md:hidden flex overflow-x-auto gap-1 px-4 pb-2 border-t border-navy-800 pt-2">
          <NavTab active={tab === 'dashboard'} onClick={() => setTab('dashboard')} icon={<Activity className="w-3.5 h-3.5" />} label="Control" />
          <NavTab active={tab === 'participants'} onClick={() => setTab('participants')} icon={<Users className="w-3.5 h-3.5" />} label="Participants" />
          <NavTab active={tab === 'competitions'} onClick={() => setTab('competitions')} icon={<Trophy className="w-3.5 h-3.5" />} label="Rounds" />
          <NavTab active={tab === 'events'} onClick={() => setTab('events')} icon={<Clock className="w-3.5 h-3.5" />} label="Events" />
          <NavTab active={tab === 'analytics'} onClick={() => setTab('analytics')} icon={<BarChart3 className="w-3.5 h-3.5" />} label="Reports" />
        </div>
      </header>

      {/* Toast */}
      {toast && (
        <div className="fixed bottom-5 right-5 z-50">
          <div className={`px-4 py-3 rounded-xl shadow-2xl border text-sm font-semibold ${
            toast.isError
              ? 'bg-rose-950/95 border-rose-500/50 text-rose-200'
              : 'bg-emerald-950/95 border-emerald-500/50 text-emerald-200'
          }`}>
            {toast.text}
          </div>
        </div>
      )}

      <main className="flex-1 max-w-[1440px] w-full mx-auto px-4 sm:px-6 py-6 space-y-6">
        {tab === 'dashboard' && (
          <>
            {/* Global Buzzer Control Bar */}
            <section className="bg-navy-900 border border-navy-700 rounded-2xl p-5 flex flex-col lg:flex-row lg:items-center justify-between gap-5">
              <div className="space-y-1.5">
                <div className="flex flex-wrap items-center gap-2.5">
                  <span className="text-xs uppercase tracking-wider text-slate-400 font-semibold">Active Round</span>
                  <RoundStatusBadge status={st?.roundStatus} />
                  <span className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold border ${
                    st?.buzzerEnabled
                      ? 'bg-red-500/20 text-red-300 border-red-500/50 animate-pulse'
                      : st?.autoLocked
                      ? 'bg-amber-500/20 text-amber-300 border-amber-500/50'
                      : 'bg-slate-700/40 text-slate-300 border-slate-600'
                  }`}>
                    {st?.buzzerEnabled ? 'BUZZERS ENABLED' : st?.autoLocked ? 'AUTO-LOCKED' : 'BUZZERS CLOSED'}
                  </span>
                </div>
                <div className="flex flex-wrap items-center gap-3">
                  <select
                    value={activeRoundId ?? ''}
                    onChange={(e) => setActiveRoundId(e.target.value ? Number(e.target.value) : null)}
                    className="px-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-sm font-bold text-white"
                  >
                    {rounds.length === 0 && <option value="">No rounds created — go to Competitions</option>}
                    {rounds.map((r) => (
                      <option key={r.id} value={r.id}>
                        R{r.roundNumber}: {r.name} ({formatBuzzerMode(r.buzzerMode)})
                      </option>
                    ))}
                  </select>
                  {st?.roundId && (
                    <span className="text-xs text-slate-400 font-mono">
                      Cycle #{st.cycleNumber} · Max Accepted: {st.buzzerMode === 'MANUAL_CONTROL' ? '∞' : st.maxAcceptedPresses}
                    </span>
                  )}
                </div>
              </div>

              {/* Giant Global Control Buttons */}
              <div className="flex flex-wrap items-center gap-3">
                <button
                  disabled={busyControl || !activeRoundId}
                  onClick={() => handleGlobalAction('enable-all')}
                  className="inline-flex items-center gap-2 px-6 py-3 rounded-xl bg-gradient-to-r from-emerald-600 to-green-600 hover:from-emerald-500 hover:to-green-500 disabled:opacity-40 text-white font-extrabold text-sm shadow-lg shadow-emerald-600/25 transition active:scale-95"
                >
                  <Power className="w-4 h-4" /> START BUZZER
                </button>
                <button
                  disabled={busyControl || !activeRoundId}
                  onClick={() => handleGlobalAction('disable-all')}
                  className="inline-flex items-center gap-2 px-6 py-3 rounded-xl bg-gradient-to-r from-red-600 to-rose-700 hover:from-red-500 hover:to-rose-600 disabled:opacity-40 text-white font-extrabold text-sm shadow-lg shadow-red-600/25 transition active:scale-95"
                >
                  <PowerOff className="w-4 h-4" /> STOP BUZZER
                </button>
                <button
                  disabled={busyControl || !activeRoundId}
                  onClick={() => handleGlobalAction('reset')}
                  className="inline-flex items-center gap-2 px-5 py-3 rounded-xl bg-amber-600/20 hover:bg-amber-600/35 border border-amber-500/50 disabled:opacity-40 text-amber-200 font-bold text-sm transition active:scale-95"
                >
                  <RotateCcw className="w-4 h-4" /> RESET ROUND
                </button>
              </div>
            </section>

            {/* KPI Cards */}
            <section className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3.5">
              <button
                type="button"
                onClick={() => { setPage(0); setTab('participants'); }}
                className="text-left bg-navy-900 hover:bg-navy-800 border border-navy-700 hover:border-blue-500/60 rounded-2xl p-4 transition group"
              >
                <div className="flex items-center justify-between text-[11px] uppercase tracking-wider text-slate-400 font-semibold">
                  <span>Total Registered</span>
                  <Users className="w-4 h-4 text-blue-400" />
                </div>
                <div className="text-2xl sm:text-3xl font-extrabold font-mono mt-1.5 text-white">
                  {summary?.totalRegistered ?? 0}
                </div>
                <div className="text-[11px] text-blue-400 group-hover:text-blue-300 font-semibold mt-1">
                  View all participants →
                </div>
              </button>
              <KpiCard label="Approved" value={summary?.approvedParticipants ?? 0} accent="text-emerald-400" />
              <KpiCard label="Active (Eligible)" value={summary?.activeParticipants ?? 0} accent="text-cyan-400" />
              <KpiCard label="Blocked" value={summary?.blockedParticipants ?? 0} accent="text-rose-400" />
              <KpiCard label="Live Connected" value={summary?.connectedParticipants ?? 0} accent="text-emerald-300" />
              <KpiCard label="Total Presses" value={summary?.totalBuzzerPresses ?? 0} accent="text-amber-300" />
            </section>

            {/* First Press Winner & Complete Press Sequence */}
            <section className="grid grid-cols-1 lg:grid-cols-3 gap-5">
              <div className="bg-gradient-to-br from-navy-900 to-navy-800 border border-amber-500/30 rounded-2xl p-5 flex flex-col justify-between">
                <div className="flex items-center gap-2 text-xs uppercase tracking-wider text-amber-400 font-bold">
                  <Trophy className="w-4 h-4" /> First Participant to Press
                </div>
                {summary?.firstPress ? (
                  <div className="mt-4 space-y-2">
                    <div className="text-2xl font-extrabold text-white">{summary.firstPress.participantName}</div>
                    <div className="text-xs text-slate-300 flex items-center gap-2">
                      <span className="font-mono px-2 py-0.5 rounded bg-navy-950 border border-navy-700">
                        {summary.firstPress.studentId}
                      </span>
                      <span>{summary.firstPress.department}</span>
                    </div>
                    <div className="p-2.5 rounded-lg bg-navy-950 border border-navy-700 mt-3">
                      <div className="text-[10px] uppercase tracking-wider text-slate-400">Official Server Timestamp (UTC)</div>
                      <div className="font-mono text-sm font-bold text-emerald-400 mt-0.5">
                        {summary.firstPress.serverTimestampDisplay}
                      </div>
                    </div>
                    <button
                      onClick={() => setInspectedEvent(summary.firstPress!)}
                      className="text-xs text-blue-400 hover:text-blue-300 font-semibold"
                    >
                      Inspect nanosecond details →
                    </button>
                  </div>
                ) : (
                  <div className="py-6 text-slate-500 text-sm">Waiting for first accepted buzzer press...</div>
                )}
              </div>

              <div className="lg:col-span-2 bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden flex flex-col">
                <div className="px-5 py-3.5 border-b border-navy-700 flex items-center justify-between">
                  <h3 className="font-bold text-white text-sm">Complete Accepted Press Sequence (Current Cycle)</h3>
                  <span className="text-xs font-mono text-emerald-400">{summary?.pressSequence.length ?? 0} accepted</span>
                </div>
                <div className="overflow-x-auto max-h-52">
                  <table className="w-full text-xs">
                    <thead className="bg-navy-950/60 uppercase tracking-wider text-slate-400 sticky top-0">
                      <tr>
                        <th className="text-left px-4 py-2">Pos</th>
                        <th className="text-left px-4 py-2">Participant</th>
                        <th className="text-left px-3 py-2">Student ID</th>
                        <th className="text-left px-3 py-2">Dept</th>
                        <th className="text-left px-4 py-2">Server Timestamp (UTC, 9-digit)</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-navy-800">
                      {(!summary?.pressSequence || summary.pressSequence.length === 0) ? (
                        <tr><td colSpan={5} className="px-4 py-6 text-center text-slate-500">No accepted presses in current cycle yet.</td></tr>
                      ) : (
                        summary.pressSequence.map((ev) => (
                          <tr
                            key={ev.eventId}
                            onClick={() => setInspectedEvent(ev)}
                            className={`hover:bg-navy-800/50 cursor-pointer ${ev.roundPressSequence === 1 ? 'bg-amber-500/5' : ''}`}
                          >
                            <td className="px-4 py-2 font-mono font-bold text-amber-300">#{ev.roundPressSequence}</td>
                            <td className="px-4 py-2 font-semibold text-white">{ev.participantName}</td>
                            <td className="px-3 py-2 font-mono text-slate-300">{ev.studentId}</td>
                            <td className="px-3 py-2 text-slate-400">{ev.department}</td>
                            <td className="px-4 py-2 font-mono text-emerald-400 whitespace-nowrap">{ev.serverTimestampDisplay}</td>
                          </tr>
                        ))
                      )}
                    </tbody>
                  </table>
                </div>
              </div>
            </section>

            {/* Live Participants Table */}
            <section className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
              <div className="px-5 py-4 border-b border-navy-700 flex flex-col md:flex-row md:items-center justify-between gap-3">
                <div className="flex items-center gap-2">
                  <Users className="w-4 h-4 text-blue-400" />
                  <h3 className="font-bold text-white text-sm">Registered Participants ({table.totalElements})</h3>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <div className="relative">
                    <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      value={search}
                      onChange={(e) => { setSearch(e.target.value); setPage(0); }}
                      placeholder="Search name, ID, college, email..."
                      className="pl-8 pr-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-white placeholder:text-slate-500 w-52"
                    />
                  </div>
                  <select
                    value={deptFilter}
                    onChange={(e) => { setDeptFilter(e.target.value); setPage(0); }}
                    className="px-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-slate-200"
                  >
                    <option value="">All Departments</option>
                    {departments.map((d) => <option key={d} value={d}>{d}</option>)}
                  </select>
                  <select
                    value={statusFilter}
                    onChange={(e) => { setStatusFilter(e.target.value as '' | AccountStatus); setPage(0); }}
                    className="px-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-slate-200"
                  >
                    <option value="">All Reg. Statuses</option>
                    <option value="PENDING">Pending Approval</option>
                    <option value="APPROVED">Approved</option>
                    <option value="REJECTED">Rejected</option>
                  </select>
                </div>
              </div>

              <div className="overflow-x-auto">
                <table className="w-full text-xs">
                  <thead className="bg-navy-950/70 uppercase tracking-wider text-slate-400">
                    <tr>
                      <th className="text-left px-4 py-3">#</th>
                      <SortTh label="Participant" col="name" onSort={toggleSort} />
                      <SortTh label="Student ID" col="studentId" onSort={toggleSort} />
                      <SortTh label="Department" col="department" onSort={toggleSort} />
                      <SortTh label="Reg Status" col="status" onSort={toggleSort} />
                      <th className="text-left px-3 py-3">Buzzer Status</th>
                      <th className="text-left px-3 py-3">Press Timestamp</th>
                      <SortTh label="Seq" col="pressSequence" onSort={toggleSort} />
                      <th className="text-left px-3 py-3">Connection</th>
                      <th className="text-right px-4 py-3">Controls</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-navy-800">
                    {table.content.length === 0 ? (
                      <tr>
                        <td colSpan={10} className="px-5 py-10 text-center text-slate-500">
                          No participants match your current filter. Participants can self-register at <code className="font-mono text-slate-400">/register</code>.
                        </td>
                      </tr>
                    ) : (
                      table.content.map((row) => (
                        <tr key={row.userId} className="hover:bg-navy-800/40">
                          <td className="px-4 py-3 font-mono text-slate-400">{row.serialNumber}</td>
                          <td className="px-3 py-3">
                            <div className="font-semibold text-white">{row.fullName}</div>
                            <div className="text-[11px] text-slate-500">{row.email}</div>
                          </td>
                          <td className="px-3 py-3 font-mono text-slate-200">{row.studentId}</td>
                          <td className="px-3 py-3 text-slate-300">
                            <div>{row.department}</div>
                            {row.college && <div className="text-[11px] text-slate-500">{row.college}</div>}
                          </td>
                          <td className="px-3 py-3"><RegStatusBadge status={row.registrationStatus} /></td>
                          <td className="px-3 py-3"><BuzzerStateBadge state={row.buzzerStatus} /></td>
                          <td className="px-3 py-3 font-mono text-emerald-300 whitespace-nowrap">
                            {row.pressTimestampDisplay || '—'}
                          </td>
                          <td className="px-3 py-3 font-mono font-bold text-amber-300">
                            {row.pressSequence ? `#${row.pressSequence}` : '—'}
                          </td>
                          <td className="px-3 py-3"><ConnectionBadge status={row.connectionStatus} /></td>
                          <td className="px-4 py-3">
                            <div className="flex items-center justify-end gap-1">
                              {row.registrationStatus === 'PENDING' && (
                                <>
                                  <button
                                    title="Approve Participant"
                                    onClick={() => handleParticipantAction(`/admin/participants/${row.userId}/approve`, `Approved ${row.fullName}`)}
                                    className="p-1.5 rounded-lg bg-emerald-600/20 hover:bg-emerald-600/35 text-emerald-400 border border-emerald-500/30"
                                  >
                                    <CheckCircle className="w-3.5 h-3.5" />
                                  </button>
                                  <button
                                    title="Reject Participant"
                                    onClick={() => handleParticipantAction(`/admin/participants/${row.userId}/reject`, `Rejected ${row.fullName}`, { reason: 'Rejected by admin' })}
                                    className="p-1.5 rounded-lg bg-rose-600/20 hover:bg-rose-600/35 text-rose-400 border border-rose-500/30"
                                  >
                                    <XCircle className="w-3.5 h-3.5" />
                                  </button>
                                </>
                              )}
                              {activeRoundId && row.registrationStatus === 'APPROVED' && (
                                row.blocked ? (
                                  <button
                                    title="Enable Participant"
                                    onClick={() => handleParticipantAction(`/admin/rounds/${activeRoundId}/participants/${row.userId}/enable`, `Enabled ${row.fullName}`)}
                                    className="p-1.5 rounded-lg bg-emerald-600/20 hover:bg-emerald-600/35 text-emerald-400 border border-emerald-500/30"
                                  >
                                    <ShieldCheck className="w-3.5 h-3.5" />
                                  </button>
                                ) : (
                                  <button
                                    title="Block Participant"
                                    onClick={() => handleParticipantAction(`/admin/rounds/${activeRoundId}/participants/${row.userId}/block`, `Blocked ${row.fullName}`, { reason: 'Blocked by administrator' })}
                                    className="p-1.5 rounded-lg bg-rose-600/20 hover:bg-rose-600/35 text-rose-400 border border-rose-500/30"
                                  >
                                    <Ban className="w-3.5 h-3.5" />
                                  </button>
                                )
                              )}
                              <button
                                title="View Press History"
                                onClick={() => openHistory(row)}
                                className="p-1.5 rounded-lg bg-navy-800 hover:bg-navy-700 text-blue-300 border border-navy-600"
                              >
                                <History className="w-3.5 h-3.5" />
                              </button>
                              <button
                                title="Delete Participant"
                                onClick={() => handleDeleteParticipant(row)}
                                className="p-1.5 rounded-lg bg-rose-600/20 hover:bg-rose-600/40 text-rose-300 border border-rose-500/40"
                              >
                                <Trash2 className="w-3.5 h-3.5" />
                              </button>
                            </div>
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>

              {table.totalPages > 1 && (
                <div className="px-5 py-3 border-t border-navy-800 flex items-center justify-between text-xs text-slate-400">
                  <span>Page {table.page + 1} of {table.totalPages} · {table.totalElements} participants</span>
                  <div className="flex gap-2">
                    <button disabled={page === 0} onClick={() => setPage((p) => p - 1)} className="px-3 py-1 rounded bg-navy-800 disabled:opacity-40">Prev</button>
                    <button disabled={page + 1 >= table.totalPages} onClick={() => setPage((p) => p + 1)} className="px-3 py-1 rounded bg-navy-800 disabled:opacity-40">Next</button>
                  </div>
                </div>
              )}
            </section>
          </>
        )}

        {tab === 'participants' && (
          <section className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
            <div className="px-5 py-4 border-b border-navy-700 flex flex-col md:flex-row md:items-center justify-between gap-3">
              <div>
                <h2 className="font-bold text-white text-base flex items-center gap-2">
                  <Users className="w-5 h-5 text-blue-400" /> All Registered Participants ({table.totalElements})
                </h2>
                <p className="text-xs text-slate-400 mt-0.5">
                  View, search, filter, block/enable, inspect history, or permanently delete registered participants.
                </p>
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <div className="relative">
                  <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                  <input
                    value={search}
                    onChange={(e) => { setSearch(e.target.value); setPage(0); }}
                    placeholder="Search name, ID, college, email..."
                    className="pl-8 pr-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-white placeholder:text-slate-500 w-56"
                  />
                </div>
                <select
                  value={deptFilter}
                  onChange={(e) => { setDeptFilter(e.target.value); setPage(0); }}
                  className="px-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-slate-200"
                >
                  <option value="">All Departments</option>
                  {departments.map((d) => <option key={d} value={d}>{d}</option>)}
                </select>
                <select
                  value={statusFilter}
                  onChange={(e) => { setStatusFilter(e.target.value as '' | AccountStatus); setPage(0); }}
                  className="px-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-slate-200"
                >
                  <option value="">All Reg. Statuses</option>
                  <option value="PENDING">Pending Approval</option>
                  <option value="APPROVED">Approved</option>
                  <option value="REJECTED">Rejected</option>
                </select>
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-xs">
                <thead className="bg-navy-950/70 uppercase tracking-wider text-slate-400">
                  <tr>
                    <th className="text-left px-4 py-3">#</th>
                    <SortTh label="Participant" col="name" onSort={toggleSort} />
                    <SortTh label="Student ID" col="studentId" onSort={toggleSort} />
                    <SortTh label="College / Dept" col="department" onSort={toggleSort} />
                    <SortTh label="Reg Status" col="status" onSort={toggleSort} />
                    <th className="text-left px-3 py-3">Accepted / Rejected</th>
                    <th className="text-left px-3 py-3">Connection</th>
                    <th className="text-right px-4 py-3">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-navy-800">
                  {table.content.length === 0 ? (
                    <tr>
                      <td colSpan={8} className="px-5 py-10 text-center text-slate-500">
                        No registered participants found.
                      </td>
                    </tr>
                  ) : (
                    table.content.map((row) => (
                      <tr key={row.userId} className="hover:bg-navy-800/40">
                        <td className="px-4 py-3 font-mono text-slate-400">{row.serialNumber}</td>
                        <td className="px-3 py-3">
                          <div className="font-semibold text-white">{row.fullName}</div>
                          <div className="text-[11px] text-slate-500">{row.email}</div>
                        </td>
                        <td className="px-3 py-3 font-mono text-slate-200">{row.studentId}</td>
                        <td className="px-3 py-3 text-slate-300">
                          <div>{row.department}</div>
                          {row.college && <div className="text-[11px] text-slate-500">{row.college}</div>}
                        </td>
                        <td className="px-3 py-3"><RegStatusBadge status={row.registrationStatus} /></td>
                        <td className="px-3 py-3 font-mono">
                          <span className="text-emerald-400">{row.acceptedCount}</span>
                          <span className="text-slate-600"> / </span>
                          <span className="text-rose-400">{row.rejectedCount}</span>
                        </td>
                        <td className="px-3 py-3"><ConnectionBadge status={row.connectionStatus} /></td>
                        <td className="px-4 py-3">
                          <div className="flex items-center justify-end gap-1.5">
                            <button
                              title="View Press History"
                              onClick={() => openHistory(row)}
                              className="inline-flex items-center gap-1 px-2 py-1 rounded-lg bg-navy-800 hover:bg-navy-700 text-blue-300 border border-navy-600 text-[11px] font-semibold"
                            >
                              <History className="w-3 h-3" /> History
                            </button>
                            <button
                              title="Delete Participant"
                              onClick={() => handleDeleteParticipant(row)}
                              className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-rose-600/20 hover:bg-rose-600/40 text-rose-300 border border-rose-500/40 text-[11px] font-semibold"
                            >
                              <Trash2 className="w-3 h-3" /> Delete
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>

            {table.totalPages > 1 && (
              <div className="px-5 py-3 border-t border-navy-800 flex items-center justify-between text-xs text-slate-400">
                <span>Page {table.page + 1} of {table.totalPages} · {table.totalElements} participants</span>
                <div className="flex gap-2">
                  <button disabled={page === 0} onClick={() => setPage((p) => p - 1)} className="px-3 py-1 rounded bg-navy-800 disabled:opacity-40">Prev</button>
                  <button disabled={page + 1 >= table.totalPages} onClick={() => setPage((p) => p + 1)} className="px-3 py-1 rounded bg-navy-800 disabled:opacity-40">Next</button>
                </div>
              </div>
            )}
          </section>
        )}

        {tab === 'competitions' && (
          <CompetitionsTab
            competitions={competitions}
            selectedCompId={selectedCompId}
            rounds={rounds}
            activeRoundId={activeRoundId}
            onSelectComp={(id) => {
              setSelectedCompId(id);
              loadCompetitionsAndRounds(id);
            }}
            onSelectRound={(id) => {
              setActiveRoundId(id);
              setTab('dashboard');
            }}
            onRefresh={refreshAll}
            onToast={showToast}
          />
        )}

        {tab === 'events' && (
          <EventsTab roundId={activeRoundId} refreshSignal={refreshSignal} onInspectEvent={setInspectedEvent} />
        )}

        {tab === 'analytics' && (
          <AnalyticsTab roundId={activeRoundId} onInspectEvent={setInspectedEvent} />
        )}
      </main>

      {/* Nanosecond Event Inspector Modal */}
      <EventInspectorModal event={inspectedEvent} onClose={() => setInspectedEvent(null)} />

      {/* Individual Participant History Modal */}
      {historyModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm p-4" onClick={() => setHistoryModal(null)}>
          <div className="w-full max-w-3xl bg-navy-900 border border-navy-600 rounded-2xl shadow-2xl overflow-hidden" onClick={(e) => e.stopPropagation()}>
            <div className="flex items-center justify-between px-6 py-4 bg-navy-800 border-b border-navy-700">
              <div>
                <h3 className="font-bold text-white">{historyModal.participant.fullName} — Press History</h3>
                <p className="text-xs text-slate-400 font-mono">
                  {historyModal.participant.studentId} · {historyModal.participant.department} · Accepted: {historyModal.participant.acceptedCount} · Rejected: {historyModal.participant.rejectedCount}
                </p>
              </div>
              <button onClick={() => setHistoryModal(null)} className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-navy-700">
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="max-h-[65vh] overflow-y-auto">
              <table className="w-full text-xs">
                <thead className="bg-navy-950/60 uppercase tracking-wider text-slate-400 sticky top-0">
                  <tr>
                    <th className="text-left px-4 py-2.5">Ev#</th>
                    <th className="text-left px-3 py-2.5">Round</th>
                    <th className="text-left px-3 py-2.5">Status</th>
                    <th className="text-left px-3 py-2.5">Reason</th>
                    <th className="text-left px-4 py-2.5">Server Timestamp (UTC)</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-navy-800">
                  {historyModal.events.length === 0 ? (
                    <tr><td colSpan={5} className="px-4 py-8 text-center text-slate-500">No attempts recorded for this participant.</td></tr>
                  ) : (
                    historyModal.events.map((ev) => (
                      <tr key={ev.eventId} className="hover:bg-navy-800/40 cursor-pointer" onClick={() => setInspectedEvent(ev)}>
                        <td className="px-4 py-2.5 font-mono">#{ev.eventSequence}</td>
                        <td className="px-3 py-2.5">R{ev.roundId} · C{ev.cycleNumber}</td>
                        <td className="px-3 py-2.5 font-bold">
                          <span className={ev.acceptanceStatus === 'ACCEPTED' ? 'text-emerald-400' : 'text-rose-400'}>
                            {ev.acceptanceStatus}
                          </span>
                        </td>
                        <td className="px-3 py-2.5 text-slate-400">{ev.rejectionReason || '—'}</td>
                        <td className="px-4 py-2.5 font-mono text-emerald-300">{ev.serverTimestampDisplay}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function NavTab({ active, onClick, icon, label }: { active: boolean; onClick: () => void; icon: React.ReactNode; label: string }) {
  return (
    <button
      onClick={onClick}
      className={`inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold whitespace-nowrap transition ${
        active
          ? 'bg-navy-800 text-white border border-navy-600'
          : 'text-slate-400 hover:text-white hover:bg-navy-800/50 border border-transparent'
      }`}
    >
      {icon}
      <span>{label}</span>
    </button>
  );
}

function KpiCard({ label, value, accent = 'text-white', icon }: { label: string; value: number; accent?: string; icon?: React.ReactNode }) {
  return (
    <div className="bg-navy-900 border border-navy-700 rounded-2xl p-4">
      <div className="flex items-center justify-between text-[11px] uppercase tracking-wider text-slate-400 font-semibold">
        <span>{label}</span>
        {icon}
      </div>
      <div className={`text-2xl sm:text-3xl font-extrabold font-mono mt-1.5 ${accent}`}>{value}</div>
    </div>
  );
}

function SortTh({ label, col, onSort }: { label: string; col: string; onSort: (c: string) => void }) {
  return (
    <th className="text-left px-3 py-3">
      <button onClick={() => onSort(col)} className="inline-flex items-center gap-1 hover:text-white uppercase">
        {label} <ArrowUpDown className="w-3 h-3" />
      </button>
    </th>
  );
}
