# BuzzerX Architecture

BuzzerX is a standalone, cloud-native real-time buzzer management platform completely separate from ExamGuard, with its own React/TypeScript frontend, Spring Boot 3 backend, MySQL 8 database, Redis real-time coordination layer, Docker/Nginx setup, and AWS EC2/RDS deployment configuration.

## High-Level Topology

```
                        HTTPS / WSS
   [Students & Admins] ─────────────► [Nginx Reverse Proxy]
                                         │        │
                      Static SPA (/) ────┘        └──── /api/* & /ws/*
                                                           │
                                             ┌─────────────┴─────────────┐
                                             ▼                           ▼
                                  [Spring Boot Instance 1]   [Spring Boot Instance N]
                                       │           │                │
                                       │           └────────┬───────┘
                                       │                    ▼
                                       │           [Redis 7 (Optional/HA)]
                                       │           - Pub/Sub event relay
                                       │           - Atomic round sequence (INCR)
                                       │           - Distributed lock / shared state
                                       ▼
                              [MySQL 8 / AWS RDS]
                              - Flyway migrations
                              - Normalized 11-table schema
                              - Immutable buzzer_events audit log
```

## Real-Time Event Channels (STOMP over WebSocket / SockJS)

| Channel | Direction | Access | Purpose |
| --- | --- | --- | --- |
| `/topic/buzzer/state` | Server → All | Authenticated | Global buzzer state snapshots (enabled/disabled, mode, locked, max winners) |
| `/topic/buzzer/participants` | Server → Admin / Participants | Authenticated (admin-scoped payload vs summary) | Participant status, connection heartbeats, press state updates |
| `/topic/buzzer/events` | Server → Admin | `ROLE_ADMIN` | Live accepted & rejected buzzer press stream with 9-digit nanosecond timestamps |
| `/topic/buzzer/round` | Server → All | Authenticated | Round transitions (opened, closed, reset, mode changes, winner count) |
| `/user/queue/notifications` | Server → User | Target user only | Personal press acceptance/rejection confirmations, block/enable notices |

## High-Precision Timestamp Architecture

Every buzzer event is recorded using `java.time.Instant` captured **on the backend server immediately upon authoritative processing**:

- `server_epoch_seconds` (`BIGINT`) — `instant.getEpochSecond()`
- `server_nanos` (`INT`) — `instant.getNano()` (0..999,999,999)
- `event_sequence` (`BIGINT`) — monotonic atomic sequence generated server-side (Redis `INCR` when Redis is enabled across instances, or in-process `AtomicLong` seeded from DB `MAX(event_sequence)` on startup in single-node mode)
- `round_press_sequence` (`INT`) — accepted ordering within the active round (`1`, `2`, `3`, ...), `NULL` for rejected presses
- `client_event_time_ms` (`BIGINT`) — informational client timestamp (never used for winner ordering)

> **Accuracy Note**: Storing nanosecond precision (`Instant` split into `BIGINT` epoch seconds and `INT` nanosecond adjustment) provides lossless nine-fractional-digit representation of the **server-received instant**. It does **not** imply physical nanosecond synchronization accuracy across different student devices or public internet latencies. Official competition ordering is strictly determined by the atomic server-side processing sequence and server receive timestamp.

## Buzzer Processing Pipeline (Authoritative Server Flow)

1. Participant clicks the buzzer button → UI enters `PENDING` state and generates a UUID idempotency key.
2. `POST /api/buzzer/press` (authenticated JWT) arrives at Spring Boot.
3. Rate limiter validates per-user/IP burst limits.
4. Backend acquires per-round coordination lock (in-memory `ReentrantLock` in single-node mode, or Redis distributed lock + Lua/INCR in multi-instance mode) inside a database transaction.
5. Backend checks idempotency key for replay protection.
6. Backend verifies: participant approved & enrolled → competition `ACTIVE` → round `OPEN` → global buzzer `ENABLED` → participant not `BLOCKED` → participant has not already recorded an accepted press in this round → mode limit not exceeded.
7. If accepted: captures `Instant.now()`, increments `event_sequence` & `round_press_sequence`, writes immutable `buzzer_events` row (`ACCEPTED`, `accepted_unique_key = roundId:userId`), updates `participant_buzzer_status`, auto-locks if Mode 2 (`FIRST_PRESS_AUTO_LOCK`) or Mode 3 reaches `max_accepted_presses`.
8. If rejected: records immutable `buzzer_events` row (`REJECTED`, reason code, `server_epoch_seconds`, `server_nanos`, `event_sequence`).
9. Broadcasts updates via STOMP (and Redis Pub/Sub if enabled) to `/topic/buzzer/events`, `/topic/buzzer/participants`, `/topic/buzzer/state` (if auto-locked), and `/user/queue/notifications`.
10. Returns authoritative result to the participant.

## Database Tables (11 Normalized Tables)

1. `roles`
2. `users`
3. `participant_profiles`
4. `competitions`
5. `competition_participants`
6. `rounds`
7. `buzzer_sessions`
8. `buzzer_events`
9. `participant_buzzer_status`
10. `admin_actions`
11. `activity_logs`

## Horizontal Scaling

When deploying multiple Spring Boot instances behind Nginx/ALB:
- Enable Redis (`APP_REDIS_ENABLED=true`) pointing to a shared Redis 7 / ElastiCache cluster.
- All STOMP broadcasts are mirrored over Redis Pub/Sub (`buzzerx:ws:*`) so participants connected to Instance A receive admin actions sent to Instance B.
- Event ordering uses Redis atomic `INCR` and per-round atomic lock/Lua coordination backed by MySQL unique constraints (`accepted_unique_key`, `event_sequence`).
- On restart, active round state is rebuilt directly from MySQL (`rounds`, `buzzer_sessions`, `participant_buzzer_status`, `MAX(event_sequence)`).
