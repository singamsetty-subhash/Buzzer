-- BuzzerX Normalized MySQL 8 Schema
-- 11 tables with foreign keys, indexes, unique constraints, and immutable audit history.

CREATE TABLE roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(40) NOT NULL,
    description VARCHAR(255) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_roles_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(160) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(160) NOT NULL,
    role_id BIGINT NOT NULL,
    account_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles (id),
    INDEX idx_users_role (role_id),
    INDEX idx_users_status (account_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE participant_profiles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    student_id VARCHAR(64) NOT NULL,
    department VARCHAR(120) NOT NULL,
    phone VARCHAR(40) NULL,
    year_of_study VARCHAR(20) NULL,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    rejection_reason VARCHAR(500) NULL,
    approved_by BIGINT NULL,
    approved_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_participant_profiles_user UNIQUE (user_id),
    CONSTRAINT uk_participant_profiles_student_id UNIQUE (student_id),
    CONSTRAINT fk_participant_profiles_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_participant_profiles_approver FOREIGN KEY (approved_by) REFERENCES users (id) ON DELETE SET NULL,
    INDEX idx_participant_profiles_dept (department),
    INDEX idx_participant_profiles_status (approval_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE competitions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(180) NOT NULL,
    code VARCHAR(40) NOT NULL,
    description TEXT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    default_buzzer_mode VARCHAR(40) NOT NULL DEFAULT 'FIRST_PRESS_AUTO_LOCK',
    default_max_winners INT NOT NULL DEFAULT 1,
    active_round_id BIGINT NULL,
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_competitions_code UNIQUE (code),
    CONSTRAINT fk_competitions_creator FOREIGN KEY (created_by) REFERENCES users (id),
    INDEX idx_competitions_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE rounds (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    competition_id BIGINT NOT NULL,
    round_number INT NOT NULL,
    name VARCHAR(180) NOT NULL,
    description VARCHAR(500) NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    buzzer_mode VARCHAR(40) NOT NULL DEFAULT 'FIRST_PRESS_AUTO_LOCK',
    max_accepted_presses INT NOT NULL DEFAULT 1,
    buzzer_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    auto_locked BOOLEAN NOT NULL DEFAULT FALSE,
    reset_count INT NOT NULL DEFAULT 0,
    cycle_number INT NOT NULL DEFAULT 1,
    opened_at TIMESTAMP(6) NULL,
    closed_at TIMESTAMP(6) NULL,
    last_enabled_at TIMESTAMP(6) NULL,
    last_disabled_at TIMESTAMP(6) NULL,
    last_reset_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_rounds_comp_number UNIQUE (competition_id, round_number),
    CONSTRAINT fk_rounds_competition FOREIGN KEY (competition_id) REFERENCES competitions (id) ON DELETE CASCADE,
    INDEX idx_rounds_competition (competition_id),
    INDEX idx_rounds_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE competitions
    ADD CONSTRAINT fk_competitions_active_round FOREIGN KEY (active_round_id) REFERENCES rounds (id) ON DELETE SET NULL;

CREATE TABLE competition_participants (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    competition_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    enrollment_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED',
    is_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    block_reason VARCHAR(500) NULL,
    joined_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_comp_participants UNIQUE (competition_id, user_id),
    CONSTRAINT fk_comp_part_comp FOREIGN KEY (competition_id) REFERENCES competitions (id) ON DELETE CASCADE,
    CONSTRAINT fk_comp_part_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_comp_part_status (competition_id, enrollment_status, is_blocked)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE buzzer_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    competition_id BIGINT NOT NULL,
    round_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    ws_session_id VARCHAR(120) NULL,
    connection_status VARCHAR(30) NOT NULL DEFAULT 'DISCONNECTED',
    client_ip VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    connected_at TIMESTAMP(6) NULL,
    disconnected_at TIMESTAMP(6) NULL,
    last_heartbeat_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_buzzer_sessions_round_user UNIQUE (round_id, user_id),
    CONSTRAINT fk_buzzer_sessions_comp FOREIGN KEY (competition_id) REFERENCES competitions (id) ON DELETE CASCADE,
    CONSTRAINT fk_buzzer_sessions_round FOREIGN KEY (round_id) REFERENCES rounds (id) ON DELETE CASCADE,
    CONSTRAINT fk_buzzer_sessions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_buzzer_sessions_conn (round_id, connection_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE participant_buzzer_status (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    competition_id BIGINT NOT NULL,
    round_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    buzzer_state VARCHAR(30) NOT NULL DEFAULT 'DISABLED',
    is_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    has_pressed_in_cycle BOOLEAN NOT NULL DEFAULT FALSE,
    last_press_sequence INT NULL,
    last_event_id VARCHAR(64) NULL,
    last_server_epoch_seconds BIGINT NULL,
    last_server_nanos INT NULL,
    accepted_press_count INT NOT NULL DEFAULT 0,
    rejected_press_count INT NOT NULL DEFAULT 0,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_part_buzzer_status_round_user UNIQUE (round_id, user_id),
    CONSTRAINT fk_part_buzzer_status_comp FOREIGN KEY (competition_id) REFERENCES competitions (id) ON DELETE CASCADE,
    CONSTRAINT fk_part_buzzer_status_round FOREIGN KEY (round_id) REFERENCES rounds (id) ON DELETE CASCADE,
    CONSTRAINT fk_part_buzzer_status_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_part_buzzer_status_state (round_id, buzzer_state, is_blocked)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Immutable event log preserving every accepted and rejected attempt with 9-digit nanosecond Instant fields.
CREATE TABLE buzzer_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL,
    event_sequence BIGINT NOT NULL,
    round_press_sequence INT NULL,
    competition_id BIGINT NOT NULL,
    round_id BIGINT NOT NULL,
    cycle_number INT NOT NULL DEFAULT 1,
    user_id BIGINT NOT NULL,
    participant_name VARCHAR(160) NOT NULL,
    student_id VARCHAR(64) NOT NULL,
    department VARCHAR(120) NOT NULL,
    acceptance_status VARCHAR(20) NOT NULL,
    rejection_reason VARCHAR(120) NULL,
    accepted_unique_key VARCHAR(120) NULL,
    idempotency_key VARCHAR(120) NOT NULL,
    server_epoch_seconds BIGINT NOT NULL,
    server_nanos INT NOT NULL,
    server_timestamp_iso VARCHAR(40) NOT NULL,
    server_timestamp_display VARCHAR(40) NOT NULL,
    client_event_time_ms BIGINT NULL,
    client_monotonic_ms DOUBLE NULL,
    ws_session_id VARCHAR(120) NULL,
    client_ip VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    processing_node VARCHAR(80) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_buzzer_events_event_id UNIQUE (event_id),
    CONSTRAINT uk_buzzer_events_sequence UNIQUE (event_sequence),
    CONSTRAINT uk_buzzer_events_accepted_once UNIQUE (accepted_unique_key),
    CONSTRAINT uk_buzzer_events_idempotency UNIQUE (round_id, user_id, idempotency_key),
    CONSTRAINT fk_buzzer_events_comp FOREIGN KEY (competition_id) REFERENCES competitions (id),
    CONSTRAINT fk_buzzer_events_round FOREIGN KEY (round_id) REFERENCES rounds (id),
    CONSTRAINT fk_buzzer_events_user FOREIGN KEY (user_id) REFERENCES users (id),
    INDEX idx_buzzer_events_round_cycle (round_id, cycle_number, acceptance_status),
    INDEX idx_buzzer_events_round_seq (round_id, cycle_number, round_press_sequence),
    INDEX idx_buzzer_events_user (user_id, created_at),
    INDEX idx_buzzer_events_ts (server_epoch_seconds, server_nanos)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE admin_actions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admin_user_id BIGINT NOT NULL,
    admin_name VARCHAR(160) NOT NULL,
    competition_id BIGINT NULL,
    round_id BIGINT NULL,
    target_user_id BIGINT NULL,
    action_type VARCHAR(60) NOT NULL,
    details VARCHAR(1000) NULL,
    server_epoch_seconds BIGINT NOT NULL,
    server_nanos INT NOT NULL,
    server_timestamp_display VARCHAR(40) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_admin_actions_admin FOREIGN KEY (admin_user_id) REFERENCES users (id),
    CONSTRAINT fk_admin_actions_comp FOREIGN KEY (competition_id) REFERENCES competitions (id) ON DELETE SET NULL,
    CONSTRAINT fk_admin_actions_round FOREIGN KEY (round_id) REFERENCES rounds (id) ON DELETE SET NULL,
    CONSTRAINT fk_admin_actions_target FOREIGN KEY (target_user_id) REFERENCES users (id) ON DELETE SET NULL,
    INDEX idx_admin_actions_round (round_id, created_at),
    INDEX idx_admin_actions_type (action_type, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE activity_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT NULL,
    actor_email VARCHAR(160) NULL,
    actor_role VARCHAR(40) NULL,
    event_type VARCHAR(80) NOT NULL,
    entity_type VARCHAR(60) NULL,
    entity_id VARCHAR(64) NULL,
    description VARCHAR(1000) NOT NULL,
    client_ip VARCHAR(64) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT fk_activity_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL,
    INDEX idx_activity_logs_type (event_type, created_at),
    INDEX idx_activity_logs_actor (actor_user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
