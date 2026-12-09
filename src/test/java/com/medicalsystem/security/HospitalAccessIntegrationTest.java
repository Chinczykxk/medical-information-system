
package com.medicalsystem.security;

import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class HospitalAccessIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private HospitalAccessService hospitalAccessService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldAllowAdminOnlyInAssignedHospital() {

        // ARRANGE
        String suffix = UUID.randomUUID()
                .toString().substring(0, 8);

        String username = "admin_" + suffix;

        Long userId = userService.createUser(
                username,
                "BezpieczneHaslo123!",
                "Jan",
                "Kowalski"
        );

        Long hospitalA = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital A " + suffix,
                "Adres A"
        );

        Long hospitalB = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital B " + suffix,
                "Adres B"
        );

        // Dodajemy rolę ADMIN, jeśli jej jeszcze nie ma
        jdbcTemplate.update(
                """
                INSERT INTO roles (code, name)
                VALUES ('ADMIN', 'Administrator')
                ON CONFLICT (code) DO NOTHING
                """
        );

        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE code = 'ADMIN'",
                Long.class
        );

        // Przypisanie administratora tylko do szpitala A
        jdbcTemplate.update(
                """
                INSERT INTO staff_assignments
                (user_id, hospital_id, role_id)
                VALUES (?, ?, ?)
                """,
                userId,
                hospitalA,
                roleId
        );

        // ASSERT
        assertTrue(
                hospitalAccessService.isHospitalAdmin(
                        username, hospitalA
                )
        );

        assertFalse(
                hospitalAccessService.isHospitalAdmin(
                        username, hospitalB
                )
        );
    }

    @Test
    void shouldRejectUnknownUser() {

        assertFalse(
                hospitalAccessService.isHospitalAdmin(
                        "nieistniejacy_uzytkownik", 999L
                )
        );
    }
}
