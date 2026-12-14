package com.medicalsystem.patient;

import com.medicalsystem.security.HospitalAccessService;
import com.medicalsystem.user.UserService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class PatientAccountService {

    private final JdbcTemplate jdbc;
    private final UserService userService;
    private final HospitalAccessService hospitalAccessService;

    public PatientAccountService(
            JdbcTemplate jdbc,
            UserService userService,
            HospitalAccessService hospitalAccessService
    ) {
        this.jdbc = jdbc;
        this.userService = userService;
        this.hospitalAccessService = hospitalAccessService;
    }

    // Dane zalogowanego pacjenta
    public record PatientProfile(
            Long id,
            String firstName,
            String lastName,
            LocalDate dateOfBirth
    ) {}

    // Historia pobytów zalogowanego pacjenta
    public record PatientStay(
            Long id,
            String hospitalName,
            String homeWardName,
            String currentWardName,
            String currentStatus,
            OffsetDateTime admittedAt,
            OffsetDateTime dischargedAt
    ) {}

    // Pobranie identyfikatora pacjenta z zalogowanego konta
    private Long requirePatientId(String username) {

        List<Long> patientIds = jdbc.query(
                """
                SELECT p.id
                FROM patients p
                JOIN users u ON u.id = p.user_id
                WHERE u.username = ?
                  AND u.active = TRUE
                """,
                (rs, rowNum) -> rs.getLong("id"),
                username
        );

        if (patientIds.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Konto nie jest powiązane z pacjentem"
            );
        }

        return patientIds.get(0);
    }

    // Utworzenie konta dla istniejącego pacjenta
    @Transactional
    public Long createPatientAccount(
            String adminUsername,
            Long hospitalId,
            Long patientId,
            String username,
            String password
    ) {

        if (!hospitalAccessService.isHospitalAdmin(
                adminUsername,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień administratora"
            );
        }

        // Sprawdzenie pacjenta w szpitalu administratora
        List<Long> availablePatients = jdbc.query(
                """
                SELECT p.id
                FROM patients p
                WHERE p.id = ?
                  AND p.user_id IS NULL
                  AND EXISTS (
                      SELECT 1
                      FROM hospital_stays hs
                      WHERE hs.patient_id = p.id
                        AND hs.hospital_id = ?
                  )
                FOR UPDATE OF p
                """,
                (rs, rowNum) -> rs.getLong("id"),
                patientId,
                hospitalId
        );

        if (availablePatients.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Pacjent nie istnieje w szpitalu lub ma już konto"
            );
        }

        // Pobranie imienia i nazwiska pacjenta
        PatientProfile patient = jdbc.queryForObject(
                """
                SELECT id, first_name, last_name, date_of_birth
                FROM patients
                WHERE id = ?
                """,
                (rs, rowNum) -> new PatientProfile(
                        rs.getLong("id"),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getObject("date_of_birth", LocalDate.class)
                ),
                patientId
        );

        // Utworzenie konta istniejącym serwisem
        Long userId = userService.createUser(
                username,
                password,
                patient.firstName(),
                patient.lastName()
        );

        // Powiązanie konta z kartoteką pacjenta
        jdbc.update(
                """
                UPDATE patients
                SET user_id = ?
                WHERE id = ?
                  AND user_id IS NULL
                """,
                userId,
                patientId
        );

        return userId;
    }

    // Pobranie własnego profilu
    @Transactional(readOnly = true)
    public PatientProfile getMyProfile(String username) {

        Long patientId = requirePatientId(username);

        return jdbc.queryForObject(
                """
                SELECT
                    id,
                    first_name,
                    last_name,
                    date_of_birth
                FROM patients
                WHERE id = ?
                """,
                (rs, rowNum) -> new PatientProfile(
                        rs.getLong("id"),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getObject("date_of_birth", LocalDate.class)
                ),
                patientId
        );
    }

    // Pobranie własnych hospitalizacji
    @Transactional(readOnly = true)
    public List<PatientStay> getMyStays(String username) {

        Long patientId = requirePatientId(username);

        return jdbc.query(
                """
                SELECT
                    hs.id,
                    h.name AS hospital_name,
                    hw.name AS home_ward_name,
                    cw.name AS current_ward_name,
                    hs.current_status,
                    hs.admitted_at,
                    hs.discharged_at

                FROM hospital_stays hs

                JOIN hospitals h
                  ON h.id = hs.hospital_id

                JOIN wards hw
                  ON hw.id = hs.home_ward_id

                LEFT JOIN wards cw
                  ON cw.id = hs.current_ward_id

                WHERE hs.patient_id = ?

                ORDER BY
                    hs.admitted_at DESC,
                    hs.id DESC
                """,
                (rs, rowNum) -> new PatientStay(
                        rs.getLong("id"),
                        rs.getString("hospital_name"),
                        rs.getString("home_ward_name"),
                        rs.getString("current_ward_name"),
                        rs.getString("current_status"),
                        rs.getObject(
                                "admitted_at",
                                OffsetDateTime.class
                        ),
                        rs.getObject(
                                "discharged_at",
                                OffsetDateTime.class
                        )
                ),
                patientId
        );
    }
}