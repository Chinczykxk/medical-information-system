
package com.medicalsystem.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class HospitalAccessService {

    private final JdbcTemplate jdbcTemplate;

    public HospitalAccessService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isHospitalAdmin(
            String username,
            Long hospitalId
    ) {

        if (username == null || hospitalId == null) {
            return false;
        }

        Boolean allowed = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM users u
                    JOIN staff_assignments sa
                        ON sa.user_id = u.id
                    JOIN roles r
                        ON r.id = sa.role_id
                    WHERE u.username = ?
                      AND u.active = TRUE
                      AND sa.hospital_id = ?
                      AND sa.active = TRUE
                      AND r.code = 'ADMIN'
                )
                """,
                Boolean.class,
                username,
                hospitalId
        );

        return Boolean.TRUE.equals(allowed);
    }

    /**
     * Sprawdza, czy użytkownik ma aktywne konto i aktywne przypisanie do wskazanego szpitala.
     * Nie sprawdza konkretnej roli ani oddziału.
     */
    public boolean hasActiveHospitalAccess(
            String username,
            Long hospitalId
    ) {
        if (username == null || hospitalId == null) {
            return false;
        }

        Boolean allowed = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM users u
                    JOIN staff_assignments sa
                        ON sa.user_id = u.id
                    WHERE u.username = ?
                      AND u.active = TRUE
                      AND sa.hospital_id = ?
                      AND sa.active = TRUE
                )
                """,
                Boolean.class,
                username,
                hospitalId
        );

        return Boolean.TRUE.equals(allowed);
    }
}
