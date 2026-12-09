
package com.medicalsystem.security;

import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminUserIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Long hospitalA;
    private Long hospitalB;
    private String adminUsername;
    private String adminPassword;

    @BeforeEach
    void prepareData() {

        String suffix = UUID.randomUUID()
                .toString().substring(0, 8);

        hospitalA = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital A " + suffix,
                "Adres A"
        );

        hospitalB = jdbcTemplate.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital B " + suffix,
                "Adres B"
        );

        // Role potrzebne podczas testu
        jdbcTemplate.update(
                """
                INSERT INTO roles (code, name)
                VALUES ('ADMIN', 'Administrator')
                ON CONFLICT (code) DO NOTHING
                """
        );

        jdbcTemplate.update(
                """
                INSERT INTO roles (code, name)
                VALUES ('DOCTOR', 'Lekarz')
                ON CONFLICT (code) DO NOTHING
                """
        );

        adminUsername = "admin_" + suffix;
        adminPassword = "BezpieczneHaslo123!";

        Long adminId = userService.createUser(
                adminUsername,
                adminPassword,
                "Jan",
                "Administrator"
        );

        Long adminRoleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE code = 'ADMIN'",
                Long.class
        );

        // Administrator należy tylko do szpitala A
        jdbcTemplate.update(
                """
                INSERT INTO staff_assignments
                (user_id, hospital_id, role_id)
                VALUES (?, ?, ?)
                """,
                adminId,
                hospitalA,
                adminRoleId
        );
    }

    // TEST 1 - administrator tworzy pracownika
    @Test
    void shouldAllowAdminToCreateDoctor() throws Exception {

        // ARRANGE - logujemy administratora
        MvcResult loginResult = mockMvc.perform(
                        formLogin()
                                .user(adminUsername)
                                .password(adminPassword)
                )
                .andExpect(authenticated())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest()
                        .getSession(false);

        assertNotNull(session);

        String newUsername = "doctor_" +
                UUID.randomUUID().toString().substring(0, 8);

        String newPassword = "NoweBezpieczneHaslo123!";

        String json = """
                {
                  "username": "%s",
                  "password": "%s",
                  "firstName": "Anna",
                  "lastName": "Nowak",
                  "roleCode": "DOCTOR"
                }
                """.formatted(newUsername, newPassword);

        // ACT - administrator tworzy lekarza
        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/staff", hospitalA)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").isNumber());

        // ASSERT - sprawdzamy konto w PostgreSQL
        Long doctorId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = ?",
                Long.class,
                newUsername
        );

        String savedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?",
                String.class,
                doctorId
        );

        assertNotEquals(newPassword, savedHash);
        assertTrue(passwordEncoder.matches(newPassword, savedHash));

        // Sprawdzamy przypisanie do szpitala i roli
        Integer assignments = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM staff_assignments sa
                JOIN roles r ON r.id = sa.role_id
                WHERE sa.user_id = ?
                  AND sa.hospital_id = ?
                  AND r.code = 'DOCTOR'
                  AND sa.active = TRUE
                """,
                Integer.class,
                doctorId,
                hospitalA
        );

        assertEquals(1, assignments);
    }

    // TEST 2 - administrator A nie zarządza szpitalem B
    @Test
    void shouldRejectAdminFromAnotherHospital() throws Exception {

        // ARRANGE
        MvcResult loginResult = mockMvc.perform(
                        formLogin()
                                .user(adminUsername)
                                .password(adminPassword)
                )
                .andExpect(authenticated())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest()
                        .getSession(false);

        assertNotNull(session);

        String newUsername = "doctor_" +
                UUID.randomUUID().toString().substring(0, 8);

        String json = """
                {
                  "username": "%s",
                  "password": "NoweBezpieczneHaslo123!",
                  "firstName": "Anna",
                  "lastName": "Nowak",
                  "roleCode": "DOCTOR"
                }
                """.formatted(newUsername);

        // ACT - próba stworzenia pracownika w szpitalu B
        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/staff", hospitalB)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isForbidden());

        // ASSERT - konto nie powinno zostać utworzone
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?",
                Integer.class,
                newUsername
        );

        assertEquals(0, count);
    }

    @Test
    void shouldRejectNormalUserCreatingStaff() throws Exception {

        String suffix = UUID.randomUUID()
                .toString().substring(0, 8);

        String username = "user_" + suffix;
        String password = "BezpieczneHaslo123!";

        // Tworzymy zwykłego użytkownika bez roli ADMIN
        userService.createUser(
                username, password, "Anna", "Nowak"
        );

        // Logujemy zwykłego użytkownika
        MvcResult loginResult = mockMvc.perform(
                        formLogin()
                                .user(username)
                                .password(password)
                )
                .andExpect(authenticated())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest()
                        .getSession(false);

        assertNotNull(session);

        String newUsername = "doctor_" + suffix;

        String json = """
            {
                "username": "%s",
                "password": "NoweBezpieczneHaslo123!",
                "firstName": "Piotr",
                "lastName": "Nowak",
                "roleCode": "DOCTOR"
            }
            """.formatted(newUsername);

        // Zwykły użytkownik próbuje stworzyć lekarza
        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/staff", hospitalA)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isForbidden());

        // Sprawdzamy, czy konto nie powstało
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?",
                Integer.class,
                newUsername
        );

        assertEquals(0, count);
    }

    @Test
    void shouldRejectCreatingAnotherAdmin() throws Exception {

        // Logujemy administratora szpitala A
        MvcResult loginResult = mockMvc.perform(
                        formLogin()
                                .user(adminUsername)
                                .password(adminPassword)
                )
                .andExpect(authenticated())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) loginResult.getRequest()
                        .getSession(false);

        assertNotNull(session);

        String newUsername = "admin_" +
                UUID.randomUUID().toString().substring(0, 8);

        String json = """
            {
                "username": "%s",
                "password": "NoweBezpieczneHaslo123!",
                "firstName": "Piotr",
                "lastName": "Nowak",
                "roleCode": "ADMIN"
            }
            """.formatted(newUsername);

        // Próba nadania roli ADMIN
        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/staff", hospitalA)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isBadRequest());

        // Konto nie może zostać utworzone
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?",
                Integer.class,
                newUsername
        );

        assertEquals(0, count);
    }


}
