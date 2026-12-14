package com.medicalsystem.patient;

import com.medicalsystem.security.HospitalAccessService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@Service
public class PatientService {

    private final PatientRepository patientRepository;
    private final HospitalAccessService hospitalAccessService;
    private final JdbcTemplate jdbc;

    // Zapytanie pobierające dostępnych pacjentów
    private static final String VISIBLE_PATIENTS_SQL = """
            SELECT
                p.id AS patient_id,
                p.first_name,
                p.last_name,
                p.date_of_birth,
                hs.id AS stay_id,
                home_ward.name AS home_ward_name,
                current_ward.name AS current_ward_name,
                hs.current_status,
                hs.current_location_note,
                hs.admitted_at
            FROM patients p

            JOIN hospital_stays hs
              ON hs.patient_id = p.id

            JOIN wards home_ward
              ON home_ward.id = hs.home_ward_id
             AND home_ward.hospital_id = hs.hospital_id

            LEFT JOIN wards current_ward
              ON current_ward.id = hs.current_ward_id
             AND current_ward.hospital_id = hs.hospital_id

            WHERE hs.hospital_id = ?
              AND hs.discharged_at IS NULL

              AND (
                  ? = TRUE

                  OR EXISTS (
                      SELECT 1
                      FROM users u

                      JOIN staff_assignments sa
                        ON sa.user_id = u.id

                      JOIN roles r
                        ON r.id = sa.role_id

                      JOIN staff_wards sw
                        ON sw.staff_assignment_id = sa.id
                       AND sw.hospital_id = sa.hospital_id

                      WHERE u.username = ?
                        AND u.active = TRUE
                        AND sa.active = TRUE
                        AND sa.hospital_id = hs.hospital_id
                        AND sw.ward_id = hs.home_ward_id

                        AND r.code IN (
                            'DOCTOR',
                            'HEAD_DOCTOR',
                            'NURSE'
                        )
                  )
              )
            """;

    // Połączenie z repozytorium i bazą danych
    public PatientService(
            PatientRepository patientRepository,
            HospitalAccessService hospitalAccessService,
            JdbcTemplate jdbc
    ) {
        this.patientRepository = patientRepository;
        this.hospitalAccessService = hospitalAccessService;
        this.jdbc = jdbc;
    }

    // Dane pacjenta zwracane do React
    public record PatientView(
            Long id,
            String firstName,
            String lastName,
            LocalDate dateOfBirth,
            Long stayId,
            String homeWardName,
            String currentWardName,
            String currentStatus,
            String currentLocationNote,
            OffsetDateTime admittedAt
    ) {}

    // Sprawdzenie dostępu do szpitala
    private void requireHospitalAccess(
            String username,
            Long hospitalId
    ) {
        if (!hospitalAccessService.hasActiveHospitalAccess(
                username,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak dostępu do wskazanego szpitala"
            );
        }
    }

    // Zamiana wyniku SQL na obiekt pacjenta
    private PatientView mapPatient(ResultSet rs)
            throws SQLException {

        return new PatientView(
                rs.getLong("patient_id"),
                rs.getString("first_name"),
                rs.getString("last_name"),
                rs.getObject("date_of_birth", LocalDate.class),
                rs.getLong("stay_id"),
                rs.getString("home_ward_name"),
                rs.getString("current_ward_name"),
                rs.getString("current_status"),
                rs.getString("current_location_note"),
                rs.getObject(
                        "admitted_at",
                        OffsetDateTime.class
                )
        );
    }

    // Tworzenie pacjenta przez administratora
    @Transactional
    public Long createPatient(
            String adminUsername,
            Long hospitalId,
            String firstName,
            String lastName,
            LocalDate dateOfBirth
    ) {
        if (!hospitalAccessService.isHospitalAdmin(
                adminUsername,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do szpitala"
            );
        }

        Patient patient = new Patient(
                firstName.trim(),
                lastName.trim(),
                dateOfBirth
        );

        return patientRepository.save(patient).getId();
    }

    // Pobranie listy aktualnie hospitalizowanych pacjentów
    @Transactional(readOnly = true)
    public List<PatientView> getPatients(
            String username,
            Long hospitalId
    ) {
        requireHospitalAccess(username, hospitalId);

        boolean admin = hospitalAccessService.isHospitalAdmin(
                username,
                hospitalId
        );

        return jdbc.query(
                VISIBLE_PATIENTS_SQL
                        + " ORDER BY p.last_name, p.first_name, hs.id",
                (rs, rowNum) -> mapPatient(rs),
                hospitalId,
                admin,
                username
        );
    }

    // Pobranie szczegółów jednego pacjenta
    @Transactional(readOnly = true)
    public PatientView getPatient(
            String username,
            Long hospitalId,
            Long patientId
    ) {
        requireHospitalAccess(username, hospitalId);

        boolean admin = hospitalAccessService.isHospitalAdmin(
                username,
                hospitalId
        );

        List<PatientView> patients = jdbc.query(
                VISIBLE_PATIENTS_SQL
                        + " AND p.id = ?"
                        + " ORDER BY hs.admitted_at DESC, hs.id DESC"
                        + " LIMIT 1",
                (rs, rowNum) -> mapPatient(rs),
                hospitalId,
                admin,
                username,
                patientId
        );

        if (patients.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Nie znaleziono dostępnego pacjenta"
            );
        }

        return patients.get(0);
    }
}