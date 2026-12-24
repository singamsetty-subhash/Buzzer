INSERT INTO roles (name, description) VALUES ('ROLE_ADMIN', 'System administrator with full buzzer and competition control') ON CONFLICT (name) DO NOTHING;
INSERT INTO roles (name, description) VALUES ('ROLE_PARTICIPANT', 'Registered student or competition participant') ON CONFLICT (name) DO NOTHING;
