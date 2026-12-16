-- Rozszerzenie istniejącej tabeli dokumentów medycznych

ALTER TABLE medical_documents
    ADD COLUMN title VARCHAR(200),
    ADD COLUMN origin VARCHAR(20) NOT NULL DEFAULT 'HOSPITAL',
    ADD COLUMN visible_to_patient BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN withdrawn_at TIMESTAMPTZ,
    ADD COLUMN withdrawn_by BIGINT REFERENCES users(id),
    ADD COLUMN withdrawal_reason VARCHAR(500);

-- Uzupełnienie tytułów istniejących dokumentów

UPDATE medical_documents
SET title = LEFT(original_filename, 200)
WHERE title IS NULL;

-- Ograniczenia poprawności danych

ALTER TABLE medical_documents
    ALTER COLUMN title SET NOT NULL,

    ADD CONSTRAINT ck_documents_title
        CHECK (length(trim(title)) > 0),

    ADD CONSTRAINT ck_documents_origin
        CHECK (origin IN ('HOSPITAL', 'PATIENT')),

    ADD CONSTRAINT ck_documents_status
        CHECK (status IN ('ACTIVE', 'WITHDRAWN')),

    ADD CONSTRAINT ck_documents_withdrawal
        CHECK (
            (
                status = 'ACTIVE'
                AND withdrawn_at IS NULL
                AND withdrawn_by IS NULL
                AND withdrawal_reason IS NULL
            )
            OR
            (
                status = 'WITHDRAWN'
                AND withdrawn_at IS NOT NULL
                AND withdrawn_by IS NOT NULL
                AND withdrawal_reason IS NOT NULL
                AND length(trim(withdrawal_reason)) > 0
            )
        );

-- Indeks do wyszukiwania dokumentów pacjenta w szpitalu

CREATE INDEX idx_documents_hospital_patient
    ON medical_documents(hospital_id, patient_id);