import { AccountStatus, BuzzerMode, ConnectionStatus, ParticipantBuzzerState, RoundStatus } from '../types';

export function RegStatusBadge({ status }: { status: AccountStatus }) {
  const styles: Record<AccountStatus, string> = {
    APPROVED: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
    PENDING: 'bg-amber-500/15 text-amber-300 border-amber-500/30',
    REJECTED: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
    BLOCKED: 'bg-red-500/20 text-red-400 border-red-500/40',
  };
  return (
    <span className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-semibold border ${styles[status]}`}>
      {status}
    </span>
  );
}

export function BuzzerStateBadge({ state }: { state: ParticipantBuzzerState }) {
  const styles: Record<ParticipantBuzzerState, string> = {
    ENABLED: 'bg-red-500/20 text-red-300 border-red-500/40',
    PRESSED: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    DISABLED: 'bg-slate-600/25 text-slate-300 border-slate-500/30',
    BLOCKED: 'bg-rose-900/40 text-rose-300 border-rose-500/50',
  };
  return (
    <span className={`inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${styles[state]}`}>
      <span className={`w-1.5 h-1.5 rounded-full ${
        state === 'ENABLED' ? 'bg-red-400 animate-pulse' :
        state === 'PRESSED' ? 'bg-emerald-400' :
        state === 'BLOCKED' ? 'bg-rose-500' : 'bg-slate-400'
      }`} />
      {state}
    </span>
  );
}

export function ConnectionBadge({ status }: { status: ConnectionStatus | boolean }) {
  const isConn = status === true || status === 'CONNECTED';
  return (
    <span className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full text-xs font-medium border ${
      isConn
        ? 'bg-emerald-500/10 text-emerald-400 border-emerald-500/30'
        : 'bg-slate-700/30 text-slate-400 border-slate-600/40'
    }`}>
      <span className={`w-2 h-2 rounded-full ${isConn ? 'bg-emerald-400 animate-pulse' : 'bg-slate-500'}`} />
      {isConn ? 'Live' : 'Offline'}
    </span>
  );
}

export function RoundStatusBadge({ status }: { status?: RoundStatus | null }) {
  if (!status) return <span className="text-slate-500 text-xs">No Round</span>;
  const styles: Record<RoundStatus, string> = {
    OPEN: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
    PENDING: 'bg-amber-500/15 text-amber-300 border-amber-500/30',
    CLOSED: 'bg-slate-600/25 text-slate-300 border-slate-500/30',
    COMPLETED: 'bg-blue-500/15 text-blue-300 border-blue-500/30',
  };
  return (
    <span className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-semibold border ${styles[status]}`}>
      {status}
    </span>
  );
}

export function formatBuzzerMode(mode: BuzzerMode): string {
  switch (mode) {
    case 'MANUAL_CONTROL': return 'Manual Control';
    case 'FIRST_PRESS_AUTO_LOCK': return 'First-Press Auto-Lock';
    case 'MULTIPLE_PARTICIPANT': return 'Multi-Participant';
  }
}
