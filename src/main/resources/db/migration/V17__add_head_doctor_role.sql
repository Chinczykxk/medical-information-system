INSERT INTO roles (code, name)
VALUES ('HEAD_DOCTOR', 'Ordynator')
    ON CONFLICT (code) DO NOTHING;