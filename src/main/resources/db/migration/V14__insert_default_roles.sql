INSERT INTO roles (code, name)
VALUES
    ('ADMIN', 'Administrator'),
    ('DOCTOR', 'Lekarz'),
    ('NURSE', 'Pielęgniarka'),
    ('TECHNICIAN', 'Technik')
    ON CONFLICT (code) DO NOTHING;
