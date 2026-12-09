
-- 1. Dodajemy login użytkownika
ALTER TABLE users
    ADD COLUMN username VARCHAR(30);

-- 2. Nadajemy istniejącym użytkownikom tymczasowe loginy
UPDATE users
SET username = 'user_' || id
WHERE username IS NULL;

-- 3. Login musi być obowiązkowy i unikalny
ALTER TABLE users
    ALTER COLUMN username SET NOT NULL;

ALTER TABLE users
    ADD CONSTRAINT uq_users_username UNIQUE (username);

-- 4. E-mail staje się opcjonalny
ALTER TABLE users
    ALTER COLUMN email DROP NOT NULL;
