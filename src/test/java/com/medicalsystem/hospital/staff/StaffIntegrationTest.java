
package com.medicalsystem.hospital.staff;

import com.medicalsystem.staff.StaffAssignment;
import com.medicalsystem.staff.StaffAssignmentRepository;
import com.medicalsystem.staff.StaffService;
import com.medicalsystem.staff.StaffWardRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class StaffIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StaffService staffService;

    @Autowired
    private StaffAssignmentRepository assignmentRepository;

    @Autowired
    private StaffWardRepository staffWardRepository;

    // TEST 1 - sprawdzenie polaczenia z baza testowa
    @Test
    void shouldUseTestDatabase() throws Exception {

        try (Connection connection = dataSource.getConnection()) {
            assertEquals(
                    "medical_system_test",
                    connection.getCatalog()
            );
        }
    }

    // TEST 2 - przypisanie pracownika do szpitala
    @Test
    void shouldSaveStaffAssignmentToDatabase() {

        // ARRANGE
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String username = "test_" + suffix;
        String email = suffix + "@example.test";
        String roleCode = "TEST_DOCTOR_" + suffix;

        Long userId = jdbcTemplate.queryForObject(
                """
                INSERT INTO users
                (username, email, password_hash, first_name, last_name)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                username,
                email,
                "fake-test-hash",
                "Jan",
                "Testowy"
        );

        Long hospitalId = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital Testowy " + suffix,
                "Adres testowy"
        );

        Long roleId = jdbcTemplate.queryForObject(
                """
                INSERT INTO roles (code, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                roleCode,
                "Lekarz testowy"
        );

        // ACT
        Long assignmentId = staffService.assignToHospital(
                userId,
                hospitalId,
                roleCode
        );

        // ASSERT
        StaffAssignment saved = assignmentRepository
                .findById(assignmentId)
                .orElseThrow();

        assertEquals(userId, saved.getUserId());
        assertEquals(hospitalId, saved.getHospitalId());
        assertEquals(roleId, saved.getRoleId());
        assertTrue(saved.isActive());
    }

    // TEST 3 - poprawne przypisanie do oddzialu
    @Test
    void shouldAssignStaffToWard() {

        // ARRANGE
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String roleCode = "TEST_NURSE_" + suffix;

        Long userId = jdbcTemplate.queryForObject(
                """
                INSERT INTO users
                (username, email, password_hash, first_name, last_name)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                "test_" + suffix,
                suffix + "@example.test",
                "fake-test-hash",
                "Anna",
                "Testowa"
        );

        Long hospitalId = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital " + suffix,
                "Adres testowy"
        );

        jdbcTemplate.update(
                """
                INSERT INTO roles (code, name)
                VALUES (?, ?)
                """,
                roleCode,
                "Pielęgniarka testowa"
        );

        Long wardId = jdbcTemplate.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalId,
                "Kardiologia"
        );

        // ACT
        Long assignmentId = staffService.assignToHospital(
                userId,
                hospitalId,
                roleCode
        );

        staffService.assignToWard(assignmentId, wardId);

        // Synchronizacja zmian JPA z PostgreSQL
        staffWardRepository.flush();

        // ASSERT
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM staff_wards
                WHERE staff_assignment_id = ?
                  AND ward_id = ?
                  AND hospital_id = ?
                """,
                Integer.class,
                assignmentId,
                wardId,
                hospitalId
        );

        assertEquals(1, count);
    }

    // TEST 4 - blokada oddzialu z innego szpitala
    @Test
    void shouldRejectWardFromAnotherHospital() {

        // ARRANGE
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String roleCode = "TEST_DOCTOR_" + suffix;

        Long userId = jdbcTemplate.queryForObject(
                """
                INSERT INTO users
                (username, email, password_hash, first_name, last_name)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                "test_" + suffix,
                suffix + "@example.test",
                "fake-test-hash",
                "Jan",
                "Testowy"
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

        jdbcTemplate.update(
                "INSERT INTO roles (code, name) VALUES (?, ?)",
                roleCode,
                "Lekarz testowy"
        );

        Long wardId = jdbcTemplate.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalB,
                "Kardiologia"
        );

        Long assignmentId = staffService.assignToHospital(
                userId,
                hospitalA,
                roleCode
        );

        // ACT + ASSERT
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> staffService.assignToWard(
                        assignmentId,
                        wardId
                )
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );
    }

    // TEST 5 - blokada ponownego przypisania do oddzialu
    @Test
    void shouldRejectDuplicateWardAssignment() {

        // ARRANGE
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String roleCode = "TEST_NURSE_" + suffix;

        Long userId = jdbcTemplate.queryForObject(
                """
                INSERT INTO users
                (username, email, password_hash, first_name, last_name)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                "test_" + suffix,
                suffix + "@example.test",
                "fake-test-hash",
                "Anna",
                "Testowa"
        );

        Long hospitalId = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital " + suffix,
                "Adres testowy"
        );

        jdbcTemplate.update(
                "INSERT INTO roles (code, name) VALUES (?, ?)",
                roleCode,
                "Pielęgniarka testowa"
        );

        Long wardId = jdbcTemplate.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalId,
                "Kardiologia"
        );

        Long assignmentId = staffService.assignToHospital(
                userId,
                hospitalId,
                roleCode
        );

        // ACT - pierwsze przypisanie
        staffService.assignToWard(assignmentId, wardId);
        staffWardRepository.flush();

        // ACT + ASSERT - ponowne przypisanie
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> staffService.assignToWard(
                        assignmentId,
                        wardId
                )
        );

        assertEquals(
                HttpStatus.CONFLICT,
                exception.getStatusCode()
        );
    }
}
