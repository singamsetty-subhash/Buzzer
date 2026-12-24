import { useEffect, useState } from 'react';
import { Download, FileSpreadsheet, FileText, FileCode, Trophy, Clock } from 'lucide-react';
import { api, downloadAuthenticatedFile } from '../../api/client';
import { AnalyticsOverview, BuzzerEventDto } from '../../types';
import { formatBuzzerMode, RoundStatusBadge } from '../StatusBadges';

export function AnalyticsTab({
  roundId,
  onInspectEvent,
}: {
  roundId: number | null;
  onInspectEvent: (ev: BuzzerEventDto) => void;
}) {
  const [data, setData] = useState<AnalyticsOverview | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    setLoading(true);
    api.get<AnalyticsOverview>('/admin/analytics', { params: roundId ? { roundId } : undefined })
      .then((res) => setData(res.data))
      .finally(() => setLoading(false));
  }, [roundId]);

  const query = roundId ? `?roundId=${roundId}` : '';

  return (
    <div className="space-y-6">
      {/* Export Bar */}
      <div className="bg-navy-900 border border-navy-700 rounded-2xl p-5 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h3 className="text-base font-bold text-white">Analytics & Official Reports</h3>
          <p className="text-xs text-slate-400 mt-0.5">
            Export complete server-recorded events with 9-digit nanosecond timestamps ({roundId ? `Round #${roundId}` : 'All Rounds'}).
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2.5">
          <button
            onClick={() => downloadAuthenticatedFile(`/admin/exports/csv${query}`, `buzzerx-report.csv`)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-navy-800 hover:bg-navy-700 border border-navy-600 text-xs font-semibold text-slate-100"
          >
            <FileCode className="w-4 h-4 text-blue-400" /> Export CSV
          </button>
          <button
            onClick={() => downloadAuthenticatedFile(`/admin/exports/excel${query}`, `buzzerx-report.xlsx`)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-emerald-600/20 hover:bg-emerald-600/35 border border-emerald-500/40 text-xs font-semibold text-emerald-300"
          >
            <FileSpreadsheet className="w-4 h-4" /> Export Excel
          </button>
          <button
            onClick={() => downloadAuthenticatedFile(`/admin/exports/pdf${query}`, `buzzerx-report.pdf`)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-rose-600/20 hover:bg-rose-600/35 border border-rose-500/40 text-xs font-semibold text-rose-300"
          >
            <FileText className="w-4 h-4" /> Export PDF
          </button>
        </div>
      </div>

      {loading || !data ? (
        <div className="p-10 text-center text-slate-400">Loading analytics...</div>
      ) : (
        <>
          {/* KPI Strip */}
          <div className="grid grid-cols-1 sm:grid-cols-4 gap-4">
            <StatCard label="Total Presses" value={data.totalPresses} accent="text-white" />
            <StatCard label="Accepted Presses" value={data.acceptedPresses} accent="text-emerald-400" />
            <StatCard label="Rejected Presses" value={data.rejectedPresses} accent="text-rose-400" />
            <div className="bg-navy-900 border border-navy-700 rounded-2xl p-4">
              <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold flex items-center gap-1">
                <Trophy className="w-3.5 h-3.5 text-amber-400" /> First Press
              </div>
              {data.firstPress ? (
                <button onClick={() => onInspectEvent(data.firstPress!)} className="text-left mt-1 group">
                  <div className="font-bold text-white group-hover:text-blue-300 truncate">{data.firstPress.participantName}</div>
                  <div className="font-mono text-[11px] text-emerald-400 mt-0.5">{data.firstPress.serverTimestampDisplay}</div>
                </button>
              ) : (
                <div className="text-sm text-slate-500 mt-2">No accepted press yet</div>
              )}
            </div>
          </div>

          {/* Participant-wise Stats */}
          <div className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
            <div className="px-5 py-4 border-b border-navy-700 font-bold text-white text-sm">Participant-Wise Statistics</div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-navy-950/60 text-xs uppercase tracking-wider text-slate-400">
                  <tr>
                    <th className="text-left px-5 py-3">Participant</th>
                    <th className="text-left px-4 py-3">Student ID</th>
                    <th className="text-left px-4 py-3">Department</th>
                    <th className="text-right px-4 py-3">Total</th>
                    <th className="text-right px-4 py-3">Accepted</th>
                    <th className="text-right px-4 py-3">Rejected</th>
                    <th className="text-right px-5 py-3">1st Wins</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-navy-800">
                  {data.participantStats.length === 0 ? (
                    <tr><td colSpan={7} className="px-5 py-8 text-center text-slate-500">No press statistics yet.</td></tr>
                  ) : (
                    data.participantStats.map((ps) => (
                      <tr key={ps.userId} className="hover:bg-navy-800/40">
                        <td className="px-5 py-3 font-semibold text-white">{ps.participantName}</td>
                        <td className="px-4 py-3 font-mono text-xs text-slate-300">{ps.studentId}</td>
                        <td className="px-4 py-3 text-slate-300">{ps.department}</td>
                        <td className="px-4 py-3 text-right font-mono">{ps.totalPresses}</td>
                        <td className="px-4 py-3 text-right font-mono text-emerald-400">{ps.acceptedPresses}</td>
                        <td className="px-4 py-3 text-right font-mono text-rose-400">{ps.rejectedPresses}</td>
                        <td className="px-5 py-3 text-right font-mono text-amber-300 font-bold">{ps.firstPressWins}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>

          {/* Round-wise Stats */}
          <div className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
            <div className="px-5 py-4 border-b border-navy-700 font-bold text-white text-sm">Round-Wise Statistics</div>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-navy-950/60 text-xs uppercase tracking-wider text-slate-400">
                  <tr>
                    <th className="text-left px-5 py-3">Round</th>
                    <th className="text-left px-4 py-3">Mode</th>
                    <th className="text-left px-4 py-3">Status</th>
                    <th className="text-right px-4 py-3">Accepted / Rejected</th>
                    <th className="text-left px-4 py-3">First Press Winner</th>
                    <th className="text-right px-5 py-3">Export</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-navy-800">
                  {data.roundStats.map((rs) => (
                    <tr key={rs.roundId} className="hover:bg-navy-800/40">
                      <td className="px-5 py-3 font-semibold text-white">R{rs.roundNumber}: {rs.roundName}</td>
                      <td className="px-4 py-3 text-xs text-slate-300">{formatBuzzerMode(rs.buzzerMode)}</td>
                      <td className="px-4 py-3"><RoundStatusBadge status={rs.status} /></td>
                      <td className="px-4 py-3 text-right font-mono text-xs">
                        <span className="text-emerald-400">{rs.acceptedPresses}</span> / <span className="text-rose-400">{rs.rejectedPresses}</span>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-300">
                        {rs.firstPress ? `${rs.firstPress.participantName} (${rs.firstPress.serverTimestampDisplay})` : '—'}
                      </td>
                      <td className="px-5 py-3 text-right">
                        <button
                          onClick={() => downloadAuthenticatedFile(`/admin/exports/pdf?roundId=${rs.roundId}`, `buzzerx-round-${rs.roundId}.pdf`)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-navy-800 hover:bg-navy-700 border border-navy-600 text-xs"
                        >
                          <Download className="w-3 h-3" /> PDF
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {/* Admin Action Audit Log */}
          <div className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
            <div className="px-5 py-4 border-b border-navy-700 font-bold text-white text-sm flex items-center gap-2">
              <Clock className="w-4 h-4 text-blue-400" /> Admin Enable / Disable & Action History
            </div>
            <div className="overflow-x-auto max-h-80">
              <table className="w-full text-xs">
                <thead className="bg-navy-950/60 uppercase tracking-wider text-slate-400 sticky top-0">
                  <tr>
                    <th className="text-left px-5 py-2.5">Timestamp (UTC, 9-digit)</th>
                    <th className="text-left px-4 py-2.5">Action</th>
                    <th className="text-left px-4 py-2.5">Actor</th>
                    <th className="text-left px-5 py-2.5">Details</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-navy-800">
                  {data.recentAdminActions.map((a) => (
                    <tr key={a.id} className="hover:bg-navy-800/40">
                      <td className="px-5 py-2.5 font-mono text-emerald-300 whitespace-nowrap">{a.serverTimestampDisplay}</td>
                      <td className="px-4 py-2.5 font-semibold text-blue-300">{a.actionType}</td>
                      <td className="px-4 py-2.5 text-slate-300">{a.adminName}</td>
                      <td className="px-5 py-2.5 text-slate-400">{a.details}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        </>
      )}
    </div>
  );
}

function StatCard({ label, value, accent }: { label: string; value: number; accent: string }) {
  return (
    <div className="bg-navy-900 border border-navy-700 rounded-2xl p-4">
      <div className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold">{label}</div>
      <div className={`text-3xl font-extrabold mt-1 font-mono ${accent}`}>{value}</div>
    </div>
  );
}
