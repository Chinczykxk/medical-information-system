
-- Dokumenty dodawane samodzielnie przez pacjenta
-- nie muszą należeć do konkretnego szpitala.

ALTER TABLE medical_documents
    ALTER COLUMN hospital_id DROP NOT NULL;

-- Rozróżnienie dokumentów szpitalnych i prywatnych.
-- Dokument szpitalny wymaga szpitala.
-- Dokument prywatny pacjenta nie jest automatycznie
-- przypisywany do szpitala ani hospitalizacji.

ALTER TABLE medical_documents
    ADD CONSTRAINT ck_documents_origin_hospital
        CHECK (
            (
                origin = 'HOSPITAL'
                    AND hospital_id IS NOT NULL
                )
                OR
            (
                origin = 'PATIENT'
                    AND hospital_id IS NULL
                    AND hospital_stay_id IS NULL
                )
            );

-- Przyspieszenie pobierania prywatnych skanów pacjenta.

CREATE INDEX idx_documents_patient_origin
    ON medical_documents (
                          patient_id,
                          origin,
                          uploaded_at DESC
        );
