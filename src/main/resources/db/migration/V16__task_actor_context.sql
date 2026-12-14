-- Kontekst wykonawcy w chwili zdarzenia.Przechowujemy tekst, ponieważ nazwa oddziału i rola pracownika mogą później się zmienić
ALTER TABLE task_status_history
    ADD COLUMN actor_role_code VARCHAR(40),
    ADD COLUMN event_ward_name VARCHAR(150);

ALTER TABLE task_change_history
    ADD COLUMN actor_role_code VARCHAR(40),
    ADD COLUMN event_ward_name VARCHAR(150);