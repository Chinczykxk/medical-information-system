
-- Rozszerzenie danych pacjentów
ALTER TABLE patients

    ADD COLUMN pesel VARCHAR(11),

    ADD COLUMN phone_number VARCHAR(30),

    ADD COLUMN contact_email VARCHAR(254),

    ADD COLUMN street VARCHAR(150),

    ADD COLUMN building_number VARCHAR(20),

    ADD COLUMN apartment_number VARCHAR(20),

    ADD COLUMN postal_code VARCHAR(20),

    ADD COLUMN city VARCHAR(100),

    ADD COLUMN country VARCHAR(100);


-- PESEL musi być unikalny
ALTER TABLE patients
    ADD CONSTRAINT uq_patients_pesel
        UNIQUE (pesel);


-- PESEL musi zawierać dokładnie 11 cyfr
ALTER TABLE patients
    ADD CONSTRAINT chk_patients_pesel_format
        CHECK (
            pesel IS NULL
                OR pesel ~ '^[0-9]{11}$'
    );
