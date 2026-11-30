-- Umożliwiamy sprawdzanie pary:
-- identyfikator pracownika i identyfikator szpitala
ALTER TABLE staff_assignments
    ADD CONSTRAINT uq_staff_assignment_hospital
        UNIQUE (id, hospital_id);

-- Umożliwiamy sprawdzanie pary:
-- identyfikator oddziału i identyfikator szpitala
ALTER TABLE wards
    ADD CONSTRAINT uq_ward_hospital
        UNIQUE (id, hospital_id);

-- Łączymy personel z oddziałami
CREATE TABLE staff_wards (
    staff_assignment_id BIGINT NOT NULL,
    ward_id BIGINT NOT NULL,
    hospital_id BIGINT NOT NULL,

    CONSTRAINT pk_staff_wards
        PRIMARY KEY (staff_assignment_id, ward_id),

    CONSTRAINT fk_staff_wards_assignment
        FOREIGN KEY (staff_assignment_id, hospital_id)
            REFERENCES staff_assignments(id, hospital_id),

    CONSTRAINT fk_staff_wards_ward
       FOREIGN KEY (ward_id, hospital_id)
           REFERENCES wards(id, hospital_id)
);
