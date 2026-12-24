import { useCallback, useEffect, useState } from 'react';
import { Search, Clock } from 'lucide-react';
import { api } from '../../api/client';
import { AcceptanceStatus, BuzzerEventDto, PageResponse } from '../../types';

export function EventsTab({
  roundId,
  refreshSignal,
  onInspectEvent,
}: {
  roundId: number | null;
  refreshSignal: number;
  onInspectEvent: (ev: BuzzerEventDto) => void;
}) {
  const [events, setEvents] = useState<PageResponse<BuzzerEventDto>>({ content: [], page: 0, size: 50, totalElements: 0, totalPages: 0 });
  const [statusFilter, setStatusFilter] = useState<'' | AcceptanceStatus>('');
  const [page, setPage] = useState(0);

  const load = useCallback(async () => {
    const params: Record<string, any> = { page, size: 50 };
    if (roundId) params.roundId = roundId;
    if (statusFilter) params.status = statusFilter;
    const { data } = await api.get<PageResponse<BuzzerEventDto>>('/admin/events', { params });
    setEvents(data);
  }, [roundId, statusFilter, page]);

  useEffect(() => {
    load();
  }, [load, refreshSignal]);

  return (
    <div className="bg-navy-900 border border-navy-700 rounded-2xl overflow-hidden">
      <div className="px-5 py-4 border-b border-navy-700 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <Clock className="w-4 h-4 text-emerald-400" />
          <h3 className="font-bold text-white text-sm">Live Event Log & 9-Digit Nanosecond Timestamps</h3>
        </div>
        <div className="flex items-center gap-2">
          <select
            value={statusFilter}
            onChange={(e) => { setStatusFilter(e.target.value as '' | AcceptanceStatus); setPage(0); }}
            className="px-3 py-1.5 rounded-lg bg-navy-950 border border-navy-700 text-xs text-slate-200"
          >
            <option value="">All Attempts</option>
            <option value="ACCEPTED">Accepted Only</option>
            <option value="REJECTED">Rejected Only</option>
          </select>
        </div>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-xs">
          <thead className="bg-navy-950/70 uppercase tracking-wider text-slate-400">
            <tr>
              <th className="text-left px-4 py-3">Ev Seq</th>
              <th className="text-left px-3 py-3">Pos</th>
              <th className="text-left px-4 py-3">Participant</th>
              <th className="text-left px-3 py-3">Student ID</th>
              <th className="text-left px-3 py-3">Status</th>
              <th className="text-left px-3 py-3">Reason</th>
              <th className="text-left px-4 py-3">Server Timestamp (UTC, 9-digit)</th>
              <th className="text-right px-4 py-3">Inspect</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-navy-800">
            {events.content.length === 0 ? (
              <tr>
                <td colSpan={8} className="px-5 py-10 text-center text-slate-500">No buzzer events recorded yet.</td>
              </tr>
            ) : (
              events.content.map((ev) => (
                <tr key={ev.eventId} className="hover:bg-navy-800/40 cursor-pointer" onClick={() => onInspectEvent(ev)}>
                  <td className="px-4 py-2.5 font-mono text-slate-300">#{ev.eventSequence}</td>
                  <td className="px-3 py-2.5 font-mono font-bold text-white">
                    {ev.roundPressSequence ? `#${ev.roundPressSequence}` : '—'}
                  </td>
                  <td className="px-4 py-2.5 font-semibold text-white">{ev.participantName}</td>
                  <td className="px-3 py-2.5 font-mono text-slate-300">{ev.studentId}</td>
                  <td className="px-3 py-2.5">
                    <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                      ev.acceptanceStatus === 'ACCEPTED'
                        ? 'bg-emerald-500/20 text-emerald-400'
                        : 'bg-rose-500/20 text-rose-400'
                    }`}>
                      {ev.acceptanceStatus}
                    </span>
                  </td>
                  <td className="px-3 py-2.5 text-slate-400">{ev.rejectionReason || '—'}</td>
                  <td className="px-4 py-2.5 font-mono text-emerald-300 whitespace-nowrap">{ev.serverTimestampDisplay}</td>
                  <td className="px-4 py-2.5 text-right">
                    <button className="inline-flex items-center gap-1 px-2 py-1 rounded bg-navy-800 hover:bg-navy-700 text-blue-300">
                      <Search className="w-3 h-3" /> Details
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {events.totalPages > 1 && (
        <div className="px-5 py-3 border-t border-navy-800 flex items-center justify-between text-xs text-slate-400">
          <span>Page {events.page + 1} of {events.totalPages} ({events.totalElements} events)</span>
          <div className="flex gap-2">
            <button disabled={page === 0} onClick={() => setPage((p) => p - 1)} className="px-3 py-1 rounded bg-navy-800 disabled:opacity-40">Prev</button>
            <button disabled={page + 1 >= events.totalPages} onClick={() => setPage((p) => p + 1)} className="px-3 py-1 rounded bg-navy-800 disabled:opacity-40">Next</button>
          </div>
        </div>
      )}
    </div>
  );
}
