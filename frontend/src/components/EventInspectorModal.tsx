import { X, Clock, ShieldCheck, Info } from 'lucide-react';
import { BuzzerEventDto } from '../types';

export function EventInspectorModal({
  event,
  onClose,
}: {
  event: BuzzerEventDto | null;
  onClose: () => void;
}) {
  if (!event) return null;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm p-4" onClick={onClose}>
      <div
        className="w-full max-w-2xl bg-navy-900 border border-navy-600 rounded-2xl shadow-2xl overflow-hidden"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between px-6 py-4 bg-navy-800 border-b border-navy-700">
          <div className="flex items-center gap-3">
            <Clock className="w-5 h-5 text-red-400" />
            <div>
              <h3 className="text-base font-bold text-white">High-Precision Event Timestamp Inspector</h3>
              <p className="text-xs text-slate-400 font-mono">{event.eventId}</p>
            </div>
          </div>
          <button onClick={onClose} className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-navy-700">
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="p-6 space-y-5 max-h-[80vh] overflow-y-auto">
          {/* Primary Nanosecond Timestamp Display */}
          <div className="p-4 rounded-xl bg-navy-950 border border-navy-700">
            <div className="flex items-center justify-between mb-2">
              <span className="text-[11px] uppercase tracking-wider text-slate-400 font-semibold">
                Official Server Receive Timestamp (UTC, 9 Fractional Digits)
              </span>
              <span className={`px-2 py-0.5 rounded-full text-[11px] font-bold ${
                event.acceptanceStatus === 'ACCEPTED'
                  ? 'bg-emerald-500/20 text-emerald-400'
                  : 'bg-rose-500/20 text-rose-400'
              }`}>
                {event.acceptanceStatus}
              </span>
            </div>
            <div className="font-mono text-2xl sm:text-3xl font-bold text-emerald-400 tracking-tight break-all">
              {event.serverTimestampDisplay}
            </div>
            <div className="grid grid-cols-3 gap-3 mt-4 pt-3 border-t border-navy-800 text-xs">
              <div>
                <div className="text-slate-500">Epoch Seconds (BIGINT)</div>
                <div className="font-mono text-slate-200 font-semibold mt-0.5">{event.serverEpochSeconds}</div>
              </div>
              <div>
                <div className="text-slate-500">Microsecond Component</div>
                <div className="font-mono text-blue-300 font-semibold mt-0.5">{event.microsecondComponent}</div>
              </div>
              <div>
                <div className="text-slate-500">Nanosecond Component</div>
                <div className="font-mono text-amber-300 font-semibold mt-0.5">{event.nanosecondComponent}</div>
              </div>
            </div>
          </div>

          {/* Detail Grid */}
          <div className="grid grid-cols-2 gap-3 text-sm">
            <InfoCell label="Participant" value={event.participantName} />
            <InfoCell label="Student ID" value={event.studentId} mono />
            <InfoCell label="Department" value={event.department} />
            <InfoCell label="Server Event Sequence" value={`#${event.eventSequence}`} mono />
            <InfoCell label="Round Press Sequence" value={event.roundPressSequence ? `#${event.roundPressSequence}` : '— (Not Accepted)'} mono />
            <InfoCell label="Competition / Round / Cycle" value={`C${event.competitionId} / R${event.roundId} / Cycle ${event.cycleNumber}`} mono />
            <InfoCell label="Rejection Reason" value={event.rejectionReason || 'None'} />
            <InfoCell label="Processing Node" value={event.processingNode || 'primary'} mono />
            <InfoCell label="Idempotency Key" value={event.idempotencyKey} mono />
            <InfoCell label="Client Event Timing (Info Only)" value={event.clientEventTimeMs ? `${event.clientEventTimeMs} ms` : 'N/A'} mono />
            <InfoCell label="Client IP" value={event.clientIp || 'N/A'} mono />
            <InfoCell label="WebSocket Session" value={event.wsSessionId || 'REST'} mono />
          </div>

          <div className="flex items-start gap-2.5 p-3.5 rounded-xl bg-blue-500/10 border border-blue-500/25 text-xs text-blue-200">
            <Info className="w-4 h-4 text-blue-400 shrink-0 mt-0.5" />
            <p>
              <strong>Measurement Disclaimer:</strong> Nanosecond representation stores the lossless <code className="font-mono text-blue-300">java.time.Instant</code> captured when the server processed this press. It does not imply physical nanosecond clock synchronization across student devices or network latency equality. Competition order is strictly determined by the atomic server sequence (<code className="font-mono text-blue-300">#{event.eventSequence}</code>).
            </p>
          </div>

          <div className="flex items-center justify-end gap-2 text-xs text-slate-400">
            <ShieldCheck className="w-4 h-4 text-emerald-400" />
            <span>Immutable server-recorded audit entry</span>
          </div>
        </div>
      </div>
    </div>
  );
}

function InfoCell({ label, value, mono }: { label: string; value: string; mono?: boolean }) {
  return (
    <div className="p-3 rounded-lg bg-navy-800/70 border border-navy-700/70">
      <div className="text-[11px] text-slate-400">{label}</div>
      <div className={`text-slate-100 mt-0.5 break-all ${mono ? 'font-mono text-xs' : 'font-medium text-sm'}`}>
        {value}
      </div>
    </div>
  );
}
