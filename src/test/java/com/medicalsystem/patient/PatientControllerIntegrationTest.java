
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
class PatientControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long hospitalId;
    private String adminUsername;
    private String adminPassword;

    @BeforeEach
    void prepareData() {

        String suffix = UUID.randomUUID()
                .toString().substring(0, 8);

        hospitalId = jdbcTemplate.queryForObject(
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
                hospitalId,
                roleId
        );
    }

    // TEST 1 - administrator dodaje pacjenta
    @Test
    void shouldCreatePatientAsHospitalAdmin() throws Exception {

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

        String json = """
                {
                  "firstName": "Anna",
                  "lastName": "Nowak",
                  "dateOfBirth": "1985-06-15"
                }
                """;

        MvcResult result = mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/patients", hospitalId)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.patientId").isNumber())
                .andReturn();

        Long patientId = Long.valueOf(
                com.jayway.jsonpath.JsonPath.read(
                        result.getResponse().getContentAsString(),
                        "$.patientId"
                ).toString()
        );

        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM patients
                WHERE id = ?
                  AND first_name = ?
                  AND last_name = ?
                """,
                Integer.class,
                patientId,
                "Anna",
                "Nowak"
        );

        assertEquals(1, count);
    }

    // TEST 2 - zwykły użytkownik nie może dodawać pacjentów
    @Test
    void shouldRejectNormalUser() throws Exception {

        String suffix = UUID.randomUUID()
                .toString().substring(0, 8);

        String username = "user_" + suffix;
        String password = "BezpieczneHaslo123!";

        userService.createUser(
                username, password, "Piotr", "Testowy"
        );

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

        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/patients", hospitalId)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                {
                                  "firstName": "Anna",
                                  "lastName": "Nowak",
                                  "dateOfBirth": "1985-06-15"
                                }
                                """)
                )
                .andExpect(status().isForbidden());
    }

    // TEST 3 - puste imię jest odrzucane
    @Test
    void shouldRejectBlankFirstName() throws Exception {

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

        mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/patients", hospitalId)
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                {
                                  "firstName": "",
                                  "lastName": "Nowak",
                                  "dateOfBirth": "1985-06-15"
                                }
                                """)
                )
                .andExpect(status().isBadRequest());
    }
}
