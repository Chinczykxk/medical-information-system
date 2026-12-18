
package com.medicalsystem.recommendation;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class RecommendationService {

    private final JdbcTemplate jdbc;

    public RecommendationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Dane zalecenia zwracane do React
    public record RecommendationView(
            Long id,
            Long hospitalStayId,
            String hospitalName,
            String title,
            String content,
            String status,
            String authorName,
            OffsetDateTime createdAt
    ) {}

    // Wspólne zapytanie pobierające aktywne zalecenia
    private static final String RECOMMENDATIONS_SQL = """
            SELECT
                rec.id,
                rec.hospital_stay_id,
                h.name AS hospital_name,
                rec.title,
                rec.content,
                rec.status,
                u.first_name || ' ' || u.last_name AS author_name,
                rec.created_at

            FROM recommendations rec

            JOIN hospital_stays hs
              ON hs.id = rec.hospital_stay_id

            JOIN hospitals h
              ON h.id = hs.hospital_id

            JOIN users u
              ON u.id = rec.created_by

            WHERE rec.status = 'ACTIVE'
            """;

    // Sprawdzenie uprawnień lekarza do hospitalizacji
    private Long requireDoctorAccess(
            String username,
            Long hospitalId,
            Long patientId,
            Long hospitalStayId
    ) {

        List<Long> users = jdbc.query(
                """
                SELECT DISTINCT u.id

                FROM users u

                JOIN staff_assignments sa
                  ON sa.user_id = u.id

                JOIN roles r
                  ON r.id = sa.role_id

                JOIN staff_wards sw
                  ON sw.staff_assignment_id = sa.id
                 AND sw.hospital_id = sa.hospital_id

                JOIN hospital_stays hs
                  ON hs.hospital_id = sa.hospital_id
                 AND hs.home_ward_id = sw.ward_id

                WHERE u.username = ?
                  AND u.active = TRUE
                  AND sa.active = TRUE
                  AND r.code IN ('DOCTOR', 'HEAD_DOCTOR')
                  AND hs.hospital_id = ?
                  AND hs.patient_id = ?
                  AND hs.id = ?
                """,
                (rs, rowNum) -> rs.getLong("id"),
                username,
                hospitalId,
                patientId,
                hospitalStayId
        );

        if (users.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do zaleceń tej hospitalizacji"
            );
        }

        return users.get(0);
    }

    // Zamiana wiersza bazy na dane dla React
    private RecommendationView mapRecommendation(
            java.sql.ResultSet rs
    ) throws java.sql.SQLException {

        return new RecommendationView(
                rs.getLong("id"),
                rs.getLong("hospital_stay_id"),
                rs.getString("hospital_name"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getString("status"),
                rs.getString("author_name"),
                rs.getObject("created_at", OffsetDateTime.class)
        );
    }

    // Lekarz tworzy zalecenie dla konkretnej hospitalizacji
    @Transactional
    public Long createRecommendation(
            String username,
            Long hospitalId,
            Long patientId,
            Long hospitalStayId,
            String title,
            String content
    ) {

        Long doctorId = requireDoctorAccess(
                username,
                hospitalId,
                patientId,
                hospitalStayId
        );

        String cleanTitle = title == null ? "" : title.trim();
        String cleanContent = content == null ? "" : content.trim();

        if (cleanTitle.isEmpty() || cleanTitle.length() > 200) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tytuł musi zawierać od 1 do 200 znaków"
            );
        }

        if (cleanContent.isEmpty() || cleanContent.length() > 5000) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Treść musi zawierać od 1 do 5000 znaków"
            );
        }

        return jdbc.queryForObject(
                """
                INSERT INTO recommendations (
                    hospital_stay_id,
                    title,
                    content,
                    status,
                    created_by
                )
                VALUES (?, ?, ?, 'ACTIVE', ?)
                RETURNING id
                """,
                Long.class,
                hospitalStayId,
                cleanTitle,
                cleanContent,
                doctorId
        );
    }

    // Lekarz pobiera zalecenia wybranej hospitalizacji
    @Transactional(readOnly = true)
    public List<RecommendationView> getHospitalStayRecommendations(
            String username,
            Long hospitalId,
            Long patientId,
            Long hospitalStayId
    ) {

        requireDoctorAccess(
                username,
                hospitalId,
                patientId,
                hospitalStayId
        );

        return jdbc.query(
                RECOMMENDATIONS_SQL
                        + """
                          AND hs.hospital_id = ?
                          AND hs.patient_id = ?
                          AND hs.id = ?

                          ORDER BY
                              rec.created_at DESC,
                              rec.id DESC
                          """,
                (rs, rowNum) -> mapRecommendation(rs),
                hospitalId,
                patientId,
                hospitalStayId
        );
    }

    // Pacjent pobiera wyłącznie własne aktywne zalecenia
    @Transactional(readOnly = true)
    public List<RecommendationView> getMyRecommendations(
            String username
    ) {

        List<Long> patientIds = jdbc.query(
                """
                SELECT p.id

                FROM patients p

                JOIN users u
                  ON u.id = p.user_id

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

        return jdbc.query(
                RECOMMENDATIONS_SQL
                        + """
                          AND hs.patient_id = ?

                          ORDER BY
                              rec.created_at DESC,
                              rec.id DESC
                          """,
                (rs, rowNum) -> mapRecommendation(rs),
                patientIds.get(0)
        );
    }
}
