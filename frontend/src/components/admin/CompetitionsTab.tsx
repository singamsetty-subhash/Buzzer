import { FormEvent, useState } from 'react';
import { Plus, Play, Square, RotateCcw, Download, Trophy, Sliders, Trash2 } from 'lucide-react';
import { api, downloadAuthenticatedFile } from '../../api/client';
import { BuzzerMode, Competition, Round } from '../../types';
import { formatBuzzerMode, RoundStatusBadge } from '../StatusBadges';

interface Props {
  competitions: Competition[];
  selectedCompId: number | null;
  rounds: Round[];
  activeRoundId: number | null;
  onSelectComp: (id: number) => void;
  onSelectRound: (id: number) => void;
  onRefresh: () => Promise<void>;
  onToast: (msg: string, isError?: boolean) => void;
}

export function CompetitionsTab({
  competitions,
  selectedCompId,
  rounds,
  activeRoundId,
  onSelectComp,
  onSelectRound,
  onRefresh,
  onToast,
}: Props) {
  const [compForm, setCompForm] = useState({
    name: '',
    code: '',
    description: '',
    defaultBuzzerMode: 'FIRST_PRESS_AUTO_LOCK' as BuzzerMode,
    defaultMaxWinners: 1,
  });
  const [roundForm, setRoundForm] = useState({
    name: '',
    description: '',
    buzzerMode: 'FIRST_PRESS_AUTO_LOCK' as BuzzerMode,
    maxAcceptedPresses: 1,
  });
  const [busy, setBusy] = useState(false);

  const handleCreateComp = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const { data } = await api.post<Competition>('/admin/competitions', compForm);
      setCompForm({ name: '', code: '', description: '', defaultBuzzerMode: 'FIRST_PRESS_AUTO_LOCK', defaultMaxWinners: 1 });
      onSelectComp(data.id);
      await onRefresh();
      onToast(`Created competition "${data.name}"`);
    } catch (err: any) {
      onToast(err.response?.data?.message || 'Failed to create competition', true);
    } finally {
      setBusy(false);
    }
  };

  const handleCreateRound = async (e: FormEvent) => {
    e.preventDefault();
    if (!selectedCompId) return;
    setBusy(true);
    try {
      const { data } = await api.post<Round>(`/admin/competitions/${selectedCompId}/rounds`, roundForm);
      setRoundForm({ name: '', description: '', buzzerMode: 'FIRST_PRESS_AUTO_LOCK', maxAcceptedPresses: 1 });
      onSelectRound(data.id);
      await onRefresh();
      onToast(`Created Round ${data.roundNumber}: "${data.name}"`);
    } catch (err: any) {
      onToast(err.response?.data?.message || 'Failed to create round', true);
    } finally {
      setBusy(false);
    }
  };

  const roundAction = async (url: string, label: string, body?: any) => {
    setBusy(true);
    try {
      await api.post(url, body);
      await onRefresh();
      onToast(label);
    } catch (err: any) {
      onToast(err.response?.data?.message || `Action failed: ${label}`, true);
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteRound = async (r: Round) => {
    if (!window.confirm(`Delete Round R${r.roundNumber}: "${r.name}"?\n\nThis will permanently remove this round and its recorded buzzer events.`)) {
      return;
    }
    setBusy(true);
    try {
      await api.delete(`/admin/rounds/${r.id}`);
      await onRefresh();
      onToast(`Deleted Round R${r.roundNumber}: "${r.name}"`);
    } catch (err: any) {
      onToast(err.response?.data?.message || 'Failed to delete round', true);
    } finally {
      setBusy(false);
    }
  };

  const updateMode = async (roundId: number, mode: BuzzerMode, maxAcceptedPresses: number) => {
    setBusy(true);
    try {
      await api.put(`/admin/rounds/${roundId}/mode`, { buzzerMode: mode, maxAcceptedPresses });
      await onRefresh();
      onToast(`Updated round mode to ${formatBuzzerMode(mode)}`);
    } catch (err: any) {
      onToast(err.response?.data?.message || 'Failed to update round mode', true);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {/* Create Forms */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <form onSubmit={handleCreateComp} className="bg-navy-900 border border-navy-700 rounded-2xl p-5 space-y-3.5">
          <div className="flex items-center gap-2 text-white font-bold">
            <Trophy className="w-4 h-4 text-amber-400" />
            <span>Create Competition</span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <input
              required
              placeholder="Competition Name"
              value={compForm.name}
              onChange={(e) => setCompForm({ ...compForm, name: e.target.value })}
              className="sm:col-span-2 px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white placeholder:text-slate-500"
            />
            <input
              required
              placeholder="CODE (e.g. QZ26)"
              value={compForm.code}
              onChange={(e) => setCompForm({ ...compForm, code: e.target.value.toUpperCase() })}
              className="px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm font-mono text-white placeholder:text-slate-500"
            />
          </div>
          <input
            placeholder="Description (optional)"
            value={compForm.description}
            onChange={(e) => setCompForm({ ...compForm, description: e.target.value })}
            className="w-full px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white placeholder:text-slate-500"
          />
          <div className="flex flex-wrap items-center gap-3">
            <select
              value={compForm.defaultBuzzerMode}
              onChange={(e) => setCompForm({ ...compForm, defaultBuzzerMode: e.target.value as BuzzerMode })}
              className="flex-1 min-w-[180px] px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white"
            >
              <option value="MANUAL_CONTROL">Mode 1: Manual Control</option>
              <option value="FIRST_PRESS_AUTO_LOCK">Mode 2: First-Press Auto-Lock</option>
              <option value="MULTIPLE_PARTICIPANT">Mode 3: Multiple Participant</option>
            </select>
            {compForm.defaultBuzzerMode === 'MULTIPLE_PARTICIPANT' && (
              <input
                type="number"
                min={1}
                max={1000}
                value={compForm.defaultMaxWinners}
                onChange={(e) => setCompForm({ ...compForm, defaultMaxWinners: Number(e.target.value) })}
                className="w-24 px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white"
                placeholder="Max"
              />
            )}
            <button
              type="submit"
              disabled={busy}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-blue-600 hover:bg-blue-500 text-sm font-semibold text-white"
            >
              <Plus className="w-4 h-4" /> Create
            </button>
          </div>
        </form>

        <form onSubmit={handleCreateRound} className="bg-navy-900 border border-navy-700 rounded-2xl p-5 space-y-3.5">
          <div className="flex items-center gap-2 text-white font-bold">
            <Sliders className="w-4 h-4 text-emerald-400" />
            <span>Create Round</span>
          </div>
          <select
            value={selectedCompId ?? ''}
            onChange={(e) => onSelectComp(Number(e.target.value))}
            className="w-full px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white"
          >
            {competitions.length === 0 && <option value="">Create a competition first</option>}
            {competitions.map((c) => (
              <option key={c.id} value={c.id}>{c.name} ({c.code})</option>
            ))}
          </select>
          <input
            required
            disabled={!selectedCompId}
            placeholder="Round Name (e.g. Rapid Fire Final)"
            value={roundForm.name}
            onChange={(e) => setRoundForm({ ...roundForm, name: e.target.value })}
            className="w-full px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white placeholder:text-slate-500 disabled:opacity-50"
          />
          <div className="flex flex-wrap items-center gap-3">
            <select
              value={roundForm.buzzerMode}
              onChange={(e) => {
                const mode = e.target.value as BuzzerMode;
                setRoundForm({
                  ...roundForm,
                  buzzerMode: mode,
                  maxAcceptedPresses: mode === 'FIRST_PRESS_AUTO_LOCK' ? 1 : Math.max(2, roundForm.maxAcceptedPresses),
                });
              }}
              className="flex-1 min-w-[180px] px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white"
            >
              <option value="MANUAL_CONTROL">Mode 1: Manual Control</option>
              <option value="FIRST_PRESS_AUTO_LOCK">Mode 2: First-Press Auto-Lock</option>
              <option value="MULTIPLE_PARTICIPANT">Mode 3: Multiple Participant</option>
            </select>
            {roundForm.buzzerMode === 'MULTIPLE_PARTICIPANT' && (
              <input
                type="number"
                min={2}
                max={1000}
                value={roundForm.maxAcceptedPresses}
                onChange={(e) => setRoundForm({ ...roundForm, maxAcceptedPresses: Number(e.target.value) })}
                className="w-24 px-3 py-2 rounded-lg bg-navy-950 border border-navy-700 text-sm text-white"
                title="Max accepted presses"
              />
            )}
            <button
              type="submit"
              disabled={busy || !selectedCompId}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-sm font-semibold text-white"
            >
              <Plus className="w-4 h-4" /> Add Round
            </button>
          </div>
        </form>
      </div>

      {/* Rounds List */}
      <div className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
        <div className="px-5 py-4 border-b border-navy-700 flex flex-wrap items-center justify-between gap-2">
          <h3 className="font-bold text-white">Rounds Management</h3>
          <span className="text-xs text-slate-400">Resetting preserves all historical events in the database</span>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead className="bg-navy-950/70 text-xs uppercase tracking-wider text-slate-400">
              <tr>
                <th className="text-left px-5 py-3">Round</th>
                <th className="text-left px-4 py-3">Status</th>
                <th className="text-left px-4 py-3">Mode</th>
                <th className="text-left px-4 py-3">Accepted / Rejected</th>
                <th className="text-left px-4 py-3">Cycle / Resets</th>
                <th className="text-right px-5 py-3">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-navy-800">
              {rounds.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-5 py-8 text-center text-slate-500">
                    No rounds created for this competition yet.
                  </td>
                </tr>
              ) : (
                rounds.map((r) => (
                  <tr
                    key={r.id}
                    className={`hover:bg-navy-800/40 ${activeRoundId === r.id ? 'bg-blue-500/5' : ''}`}
                  >
                    <td className="px-5 py-3">
                      <button onClick={() => onSelectRound(r.id)} className="text-left group">
                        <div className="font-semibold text-white group-hover:text-blue-400">
                          R{r.roundNumber}: {r.name}
                          {activeRoundId === r.id && (
                            <span className="ml-2 text-[10px] px-1.5 py-0.5 rounded bg-blue-500/20 text-blue-300">ACTIVE</span>
                          )}
                        </div>
                        <div className="text-xs text-slate-500">{r.buzzerEnabled ? 'Buzzers ENABLED' : r.autoLocked ? 'AUTO-LOCKED' : 'Buzzers CLOSED'}</div>
                      </button>
                    </td>
                    <td className="px-4 py-3"><RoundStatusBadge status={r.status} /></td>
                    <td className="px-4 py-3">
                      <select
                        value={r.buzzerMode}
                        onChange={(e) => {
                          const m = e.target.value as BuzzerMode;
                          updateMode(r.id, m, m === 'FIRST_PRESS_AUTO_LOCK' ? 1 : m === 'MULTIPLE_PARTICIPANT' ? Math.max(2, r.maxAcceptedPresses) : r.maxAcceptedPresses);
                        }}
                        className="px-2 py-1 rounded bg-navy-950 border border-navy-700 text-xs text-slate-200"
                      >
                        <option value="MANUAL_CONTROL">Manual Control</option>
                        <option value="FIRST_PRESS_AUTO_LOCK">First-Press Auto-Lock</option>
                        <option value="MULTIPLE_PARTICIPANT">Multi-Participant</option>
                      </select>
                      {r.buzzerMode === 'MULTIPLE_PARTICIPANT' && (
                        <input
                          type="number"
                          min={2}
                          max={1000}
                          defaultValue={r.maxAcceptedPresses}
                          onBlur={(e) => updateMode(r.id, r.buzzerMode, Number(e.target.value) || 2)}
                          className="ml-2 w-14 px-1.5 py-1 rounded bg-navy-950 border border-navy-700 text-xs text-white"
                          title="Max winners"
                        />
                      )}
                    </td>
                    <td className="px-4 py-3 font-mono text-xs">
                      <span className="text-emerald-400">{r.totalAcceptedCount}</span>
                      <span className="text-slate-600"> / </span>
                      <span className="text-rose-400">{r.totalRejectedCount}</span>
                    </td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-300">
                      C{r.cycleNumber} ({r.resetCount} resets)
                    </td>
                    <td className="px-5 py-3">
                      <div className="flex items-center justify-end gap-1.5">
                        {r.status !== 'OPEN' ? (
                          <button
                            onClick={() => roundAction(`/admin/rounds/${r.id}/open`, `Opened Round ${r.roundNumber}`)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-600/20 hover:bg-emerald-600/35 border border-emerald-500/40 text-emerald-300 text-xs font-semibold"
                          >
                            <Play className="w-3 h-3" /> Open
                          </button>
                        ) : (
                          <button
                            onClick={() => roundAction(`/admin/rounds/${r.id}/close`, `Closed Round ${r.roundNumber}`)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-slate-600/25 hover:bg-slate-600/40 border border-slate-500/40 text-slate-200 text-xs font-semibold"
                          >
                            <Square className="w-3 h-3" /> Close
                          </button>
                        )}
                        <button
                          onClick={() => roundAction(`/admin/rounds/${r.id}/buzzer/reset`, `Reset Round ${r.roundNumber}`)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-amber-600/20 hover:bg-amber-600/35 border border-amber-500/40 text-amber-300 text-xs font-semibold"
                        >
                          <RotateCcw className="w-3 h-3" /> Reset
                        </button>
                        <button
                          onClick={() => downloadAuthenticatedFile(`/admin/exports/csv?roundId=${r.id}`, `buzzerx-round-${r.id}.csv`)}
                          title="Export Round CSV"
                          className="p-1.5 rounded-lg bg-navy-800 hover:bg-navy-700 border border-navy-600 text-slate-300"
                        >
                          <Download className="w-3.5 h-3.5" />
                        </button>
                        <button
                          disabled={busy}
                          onClick={() => handleDeleteRound(r)}
                          title="Delete Round"
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-rose-600/20 hover:bg-rose-600/35 border border-rose-500/40 disabled:opacity-50 text-rose-300 text-xs font-semibold"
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
      </div>
    </div>
  );
}
