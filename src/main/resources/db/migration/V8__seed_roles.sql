-- V8: seed canonical roles
INSERT INTO roles (name) VALUES
    ('READER'),
    ('REVIEWER'),
    ('ADMIN'),
    ('SUPER_ADMIN')
ON CONFLICT (name) DO NOTHING;
