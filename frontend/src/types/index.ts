export type RoleName = 'ROLE_ADMIN' | 'ROLE_PARTICIPANT';
export type AccountStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'BLOCKED';
export type CompetitionStatus = 'DRAFT' | 'ACTIVE' | 'COMPLETED' | 'ARCHIVED';
export type RoundStatus = 'PENDING' | 'OPEN' | 'CLOSED' | 'COMPLETED';
export type BuzzerMode = 'MANUAL_CONTROL' | 'FIRST_PRESS_AUTO_LOCK' | 'MULTIPLE_PARTICIPANT';
export type ParticipantBuzzerState = 'DISABLED' | 'ENABLED' | 'PRESSED' | 'BLOCKED';
export type AcceptanceStatus = 'ACCEPTED' | 'REJECTED';
export type ConnectionStatus = 'CONNECTED' | 'DISCONNECTED';

export interface UserInfo {
  id: number;
  email: string;
  fullName: string;
  role: RoleName;
  accountStatus: AccountStatus;
  studentId?: string;
  college?: string;
  department?: string;
  phone?: string;
  yearOfStudy?: string;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  user: UserInfo;
}

export interface Competition {
  id: number;
  name: string;
  code: string;
  description?: string;
  status: CompetitionStatus;
  defaultBuzzerMode: BuzzerMode;
  defaultMaxWinners: number;
  activeRoundId?: number;
  participantCount: number;
  roundCount: number;
  createdAt: string;
}

export interface Round {
  id: number;
  competitionId: number;
  competitionName: string;
  roundNumber: number;
  name: string;
  description?: string;
  status: RoundStatus;
  buzzerMode: BuzzerMode;
  maxAcceptedPresses: number;
  buzzerEnabled: boolean;
  autoLocked: boolean;
  resetCount: number;
  cycleNumber: number;
  acceptedCountInCycle: number;
  totalAcceptedCount: number;
  totalRejectedCount: number;
  openedAt?: string;
  closedAt?: string;
  lastEnabledAt?: string;
  lastDisabledAt?: string;
  lastResetAt?: string;
}

export interface BuzzerEventDto {
  eventId: string;
  eventSequence: number;
  roundPressSequence?: number | null;
  competitionId: number;
  roundId: number;
  cycleNumber: number;
  userId: number;
  participantName: string;
  studentId: string;
  department: string;
  acceptanceStatus: AcceptanceStatus;
  rejectionReason?: string | null;
  idempotencyKey: string;
  serverEpochSeconds: number;
  serverNanos: number;
  microsecondComponent: string;
  nanosecondComponent: string;
  serverTimestampIso: string;
  serverTimestampDisplay: string;
  clientEventTimeMs?: number | null;
  clientMonotonicMs?: number | null;
  wsSessionId?: string | null;
  clientIp?: string | null;
  processingNode?: string | null;
}

export interface GlobalBuzzerState {
  competitionId?: number | null;
  competitionName?: string | null;
  roundId?: number | null;
  roundNumber?: number | null;
  roundName?: string | null;
  roundStatus?: RoundStatus | null;
  buzzerMode: BuzzerMode;
  maxAcceptedPresses: number;
  buzzerEnabled: boolean;
  autoLocked: boolean;
  cycleNumber: number;
  resetCount: number;
  acceptedCountInCycle: number;
  firstPress?: BuzzerEventDto | null;
  serverTimestampDisplay: string;
  serverEpochSeconds: number;
  serverNanos: number;
}

export interface ParticipantRow {
  serialNumber: number;
  userId: number;
  fullName: string;
  email: string;
  studentId: string;
  college?: string;
  department: string;
  phone?: string;
  yearOfStudy?: string;
  registrationStatus: AccountStatus;
  buzzerStatus: ParticipantBuzzerState;
  blocked: boolean;
  hasPressedInCycle: boolean;
  pressSequence?: number | null;
  pressTimestampDisplay?: string | null;
  pressEpochSeconds?: number | null;
  pressNanos?: number | null;
  acceptedCount: number;
  rejectedCount: number;
  connectionStatus: ConnectionStatus;
}

export interface DashboardSummary {
  totalRegistered: number;
  approvedParticipants: number;
  pendingParticipants: number;
  activeParticipants: number;
  blockedParticipants: number;
  connectedParticipants: number;
  totalBuzzerPresses: number;
  acceptedBuzzerPresses: number;
  rejectedBuzzerPresses: number;
  currentState: GlobalBuzzerState;
  firstPress?: BuzzerEventDto | null;
  pressSequence: BuzzerEventDto[];
}

export interface ParticipantDashboard {
  userId: number;
  fullName: string;
  studentId: string;
  college?: string;
  department: string;
  registrationStatus: AccountStatus;
  competitionId?: number | null;
  competitionName?: string | null;
  roundId?: number | null;
  roundNumber?: number | null;
  roundName?: string | null;
  roundStatus?: RoundStatus | null;
  buzzerMode: BuzzerMode;
  maxAcceptedPresses: number;
  cycleNumber: number;
  globalBuzzerEnabled: boolean;
  autoLocked: boolean;
  blocked: boolean;
  buzzerState: ParticipantBuzzerState;
  myPressSequence?: number | null;
  myPressTimestampDisplay?: string | null;
  myPressEpochSeconds?: number | null;
  myPressNanos?: number | null;
  myLastEventId?: string | null;
  acceptedCountInCycle: number;
  connectionStatus: ConnectionStatus;
  recentHistory: BuzzerEventDto[];
}

export interface BuzzerPressResponse {
  accepted: boolean;
  duplicateIdempotentReplay: boolean;
  message: string;
  rejectionReason?: string | null;
  currentBuzzerState: ParticipantBuzzerState;
  roundPressSequence?: number | null;
  event: BuzzerEventDto;
}

export interface AdminActionDto {
  id: number;
  adminUserId: number;
  adminName: string;
  competitionId?: number | null;
  roundId?: number | null;
  targetUserId?: number | null;
  actionType: string;
  details: string;
  serverEpochSeconds: number;
  serverNanos: number;
  serverTimestampDisplay: string;
}

export interface ParticipantStat {
  userId: number;
  participantName: string;
  studentId: string;
  department: string;
  totalPresses: number;
  acceptedPresses: number;
  rejectedPresses: number;
  firstPressWins: number;
}

export interface RoundStat {
  roundId: number;
  roundNumber: number;
  roundName: string;
  buzzerMode: BuzzerMode;
  status: RoundStatus;
  resetCount: number;
  totalPresses: number;
  acceptedPresses: number;
  rejectedPresses: number;
  firstPress?: BuzzerEventDto | null;
}

export interface AnalyticsOverview {
  totalPresses: number;
  acceptedPresses: number;
  rejectedPresses: number;
  firstPress?: BuzzerEventDto | null;
  pressSequence: BuzzerEventDto[];
  participantStats: ParticipantStat[];
  roundStats: RoundStat[];
  recentAdminActions: AdminActionDto[];
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}
