
package com.medicalsystem.patient;

import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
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
class HospitalStayIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserService userService;

    @Autowired
    private PatientService patientService;

    private Long hospitalA;
    private Long hospitalB;
    private Long wardA;
    private Long wardB;
    private Long patientId;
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

        wardA = jdbcTemplate.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalA,
                "Kardiologia"
        );

        wardB = jdbcTemplate.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalB,
                "Neurologia"
        );

        jdbcTemplate.update(
                """
                INSERT INTO roles (code, name)
                VALUES ('ADMIN', 'Administrator')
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

        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE code = 'ADMIN'",
                Long.class
        );

        jdbcTemplate.update(
                """
                INSERT INTO staff_assignments
                (user_id, hospital_id, role_id)
                VALUES (?, ?, ?)
                """,
                adminId,
                hospitalA,
                roleId
        );

        patientId = patientService.createPatient(
                adminUsername,
                hospitalA,
                "Anna",
                "Nowak",
                LocalDate.of(1985, 6, 15)
        );
    }

    private MockHttpSession loginAdmin() throws Exception {

        MvcResult result = mockMvc.perform(
                        formLogin()
                                .user(adminUsername)
                                .password(adminPassword)
                )
                .andExpect(authenticated())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest().getSession(false);

        assertNotNull(session);
        return session;
    }

    // TEST 1 - poprawne przyjęcie pacjenta
    @Test
    void shouldAdmitPatientToWard() throws Exception {

        MockHttpSession session = loginAdmin();

        String json = """
                {
                    "patientId": %d,
                    "wardId": %d
                }
                """.formatted(patientId, wardA);

        MvcResult result = mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/stays", hospitalA)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.stayId").isNumber())
                .andReturn();

        Number returnedId = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.stayId"
        );

        Long stayId = returnedId.longValue();

        // Sprawdzamy hospitalizację
        Integer stays = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM hospital_stays
                WHERE id = ?
                  AND patient_id = ?
                  AND hospital_id = ?
                  AND home_ward_id = ?
                  AND current_ward_id = ?
                  AND current_status = 'ON_WARD'
                """,
                Integer.class,
                stayId,
                patientId,
                hospitalA,
                wardA,
                wardA
        );

        assertEquals(1, stays);

        // Sprawdzamy pierwszy wpis historii lokalizacji
        Integer history = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM patient_location_history
                WHERE hospital_stay_id = ?
                  AND hospital_id = ?
                  AND location_ward_id = ?
                  AND status = 'ON_WARD'
                """,
                Integer.class,
                stayId,
                hospitalA,
                wardA
        );

        assertEquals(1, history);
    }

    // TEST 2 - oddział z innego szpitala
    @Test
    void shouldRejectWardFromAnotherHospital() throws Exception {

        MockHttpSession session = loginAdmin();

        String json = """
                {
                    "patientId": %d,
                    "wardId": %d
                }
                """.formatted(patientId, wardB);

        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/stays", hospitalA)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isConflict());

        // Nie powinna powstać żadna hospitalizacja
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM hospital_stays
                WHERE patient_id = ?
                  AND hospital_id = ?
                """,
                Integer.class,
                patientId,
                hospitalA
        );

        assertEquals(0, count);
    }
}
