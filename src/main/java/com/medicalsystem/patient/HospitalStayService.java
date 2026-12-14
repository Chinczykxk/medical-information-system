package com.medicalsystem.patient;

import com.medicalsystem.hospital.Ward;
import com.medicalsystem.hospital.WardRepository;
import com.medicalsystem.security.HospitalAccessService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class HospitalStayService {

    private final HospitalStayRepository stayRepository;
    private final PatientRepository patientRepository;
    private final WardRepository wardRepository;
    private final HospitalAccessService hospitalAccessService;
    private final JdbcTemplate jdbcTemplate;

    // Zapytanie pobierające hospitalizacje
    private static final String VISIBLE_STAYS_SQL = """
            SELECT
                hs.id,
                hs.patient_id,
                hs.hospital_id,
                h.name AS hospital_name,
                hs.home_ward_id,
                hw.name AS home_ward_name,
                hs.current_ward_id,
                cw.name AS current_ward_name,
                hs.current_status,
                hs.current_location_note,
                hs.admitted_at,
                hs.discharged_at

            FROM hospital_stays hs

            JOIN hospitals h
              ON h.id = hs.hospital_id

            JOIN wards hw
              ON hw.id = hs.home_ward_id
             AND hw.hospital_id = hs.hospital_id

            LEFT JOIN wards cw
              ON cw.id = hs.current_ward_id
             AND cw.hospital_id = hs.hospital_id

            WHERE hs.hospital_id = ?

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

    // Połączenie z repozytoriami i bazą
    public HospitalStayService(
            HospitalStayRepository stayRepository,
            PatientRepository patientRepository,
            WardRepository wardRepository,
            HospitalAccessService hospitalAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.stayRepository = stayRepository;
        this.patientRepository = patientRepository;
        this.wardRepository = wardRepository;
        this.hospitalAccessService = hospitalAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    // Dane hospitalizacji zwracane do React
    public record StayView(
            Long id,
            Long patientId,
            Long hospitalId,
            String hospitalName,
            Long homeWardId,
            String homeWardName,
            Long currentWardId,
            String currentWardName,
            String currentStatus,
            String currentLocationNote,
            OffsetDateTime admittedAt,
            OffsetDateTime dischargedAt
    ) {}

    // Dane jednego wpisu historii lokalizacji
    public record LocationHistoryView(
            Long id,
            Long hospitalStayId,
            Long locationWardId,
            String wardName,
            String status,
            OffsetDateTime changedAt,
            Long changedBy,
            String changedByName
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

    // Zamiana wyniku SQL na obiekt hospitalizacji
    private StayView mapStay(
            java.sql.ResultSet rs
    ) throws java.sql.SQLException {

        return new StayView(
                rs.getLong("id"),
                rs.getLong("patient_id"),
                rs.getLong("hospital_id"),
                rs.getString("hospital_name"),
                rs.getLong("home_ward_id"),
                rs.getString("home_ward_name"),
                rs.getObject("current_ward_id", Long.class),
                rs.getString("current_ward_name"),
                rs.getString("current_status"),
                rs.getString("current_location_note"),
                rs.getObject(
                        "admitted_at",
                        OffsetDateTime.class
                ),
                rs.getObject(
                        "discharged_at",
                        OffsetDateTime.class
                )
        );
    }

    // Przyjęcie pacjenta do szpitala
    @Transactional
    public Long admitPatient(
            String adminUsername,
            Long hospitalId,
            Long patientId,
            Long wardId
    ) {

        // Sprawdzenie uprawnień administratora
        if (!hospitalAccessService.isHospitalAdmin(
                adminUsername,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do szpitala"
            );
        }

        // Sprawdzenie pacjenta
        if (!patientRepository.existsById(patientId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Pacjent nie istnieje"
            );
        }

        // Sprawdzenie oddziału
        Ward ward = wardRepository.findById(wardId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Oddział nie istnieje"
                ));

        // Sprawdzenie szpitala oddziału
        if (!hospitalId.equals(ward.getHospitalId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Oddział należy do innego szpitala"
            );
        }

        // Utworzenie hospitalizacji
        HospitalStay stay = new HospitalStay(
                patientId,
                hospitalId,
                wardId
        );

        Long stayId = stayRepository
                .saveAndFlush(stay)
                .getId();

        // Pobranie ID administratora
        Long adminId = jdbcTemplate.queryForObject(
                """
                SELECT id
                FROM users
                WHERE username = ?
                """,
                Long.class,
                adminUsername
        );

        // Zapisanie pierwszej lokalizacji
        jdbcTemplate.update(
                """
                INSERT INTO patient_location_history (
                    hospital_stay_id,
                    hospital_id,
                    location_ward_id,
                    status,
                    changed_by
                )
                VALUES (?, ?, ?, ?, ?)
                """,
                stayId,
                hospitalId,
                wardId,
                "ON_WARD",
                adminId
        );

        return stayId;
    }

    // Pobranie historii hospitalizacji pacjenta
    @Transactional(readOnly = true)
    public List<StayView> getPatientStays(
            String username,
            Long hospitalId,
            Long patientId
    ) {
        requireHospitalAccess(username, hospitalId);

        boolean admin = hospitalAccessService.isHospitalAdmin(
                username,
                hospitalId
        );

        return jdbcTemplate.query(
                VISIBLE_STAYS_SQL
                        + """
                           AND hs.patient_id = ?
                           ORDER BY
                               hs.admitted_at DESC,
                               hs.id DESC
                           """,
                (rs, rowNum) -> mapStay(rs),
                hospitalId,
                admin,
                username,
                patientId
        );
    }

    // Pobranie konkretnej hospitalizacji
    @Transactional(readOnly = true)
    public StayView getStay(
            String username,
            Long hospitalId,
            Long stayId
    ) {
        requireHospitalAccess(username, hospitalId);

        boolean admin = hospitalAccessService.isHospitalAdmin(
                username,
                hospitalId
        );

        List<StayView> stays = jdbcTemplate.query(
                VISIBLE_STAYS_SQL
                        + " AND hs.id = ?",
                (rs, rowNum) -> mapStay(rs),
                hospitalId,
                admin,
                username,
                stayId
        );

        if (stays.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Nie znaleziono dostępnej hospitalizacji"
            );
        }

        return stays.get(0);
    }

    // Pobranie historii lokalizacji hospitalizacji
    @Transactional(readOnly = true)
    public List<LocationHistoryView> getLocationHistory(
            String username,
            Long hospitalId,
            Long stayId
    ) {

        // Sprawdzenie dostępu do hospitalizacji
        getStay(username, hospitalId, stayId);

        return jdbcTemplate.query(
                """
                SELECT
                    plh.id,
                    plh.hospital_stay_id,
                    plh.location_ward_id,
                    w.name AS ward_name,
                    plh.status,
                    plh.changed_at,
                    plh.changed_by,

                    u.first_name || ' ' || u.last_name
                        AS changed_by_name

                FROM patient_location_history plh

                LEFT JOIN wards w
                  ON w.id = plh.location_ward_id
                 AND w.hospital_id = plh.hospital_id

                JOIN users u
                  ON u.id = plh.changed_by

                WHERE plh.hospital_stay_id = ?
                  AND plh.hospital_id = ?

                ORDER BY
                    plh.changed_at,
                    plh.id
                """,
                (rs, rowNum) -> new LocationHistoryView(
                        rs.getLong("id"),
                        rs.getLong("hospital_stay_id"),
                        rs.getObject(
                                "location_ward_id",
                                Long.class
                        ),
                        rs.getString("ward_name"),
                        rs.getString("status"),
                        rs.getObject(
                                "changed_at",
                                OffsetDateTime.class
                        ),
                        rs.getLong("changed_by"),
                        rs.getString("changed_by_name")
                ),
                stayId,
                hospitalId
        );
    }
}