
package com.medicalsystem.task;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TaskIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserService userService;

    private Long hospitalId;
    private Long wardId;
    private Long otherWardId;

    private Long doctorId;
    private Long technicianId;

    private String doctorUsername;
    private String technicianUsername;
    private String outsiderUsername;

    private static final String PASSWORD = "BezpieczneHaslo123!";

    @BeforeEach
    void prepareData() {

        String suffix = UUID.randomUUID()
                .toString().substring(0, 8);

        hospitalId = jdbc.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                "Szpital " + suffix,
                "Adres testowy"
        );

        wardId = jdbc.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalId,
                "Kardiologia " + suffix
        );

        otherWardId = jdbc.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                hospitalId,
                "Neurologia " + suffix
        );

        doctorUsername = "doctor_" + suffix;
        technicianUsername = "tech_" + suffix;
        outsiderUsername = "other_" + suffix;

        doctorId = userService.createUser(
                doctorUsername, PASSWORD, "Jan", "Lekarz"
        );

        technicianId = userService.createUser(
                technicianUsername, PASSWORD, "Adam", "Technik"
        );

        Long outsiderId = userService.createUser(
                outsiderUsername, PASSWORD, "Piotr", "Technik"
        );

        assignStaff(doctorId, "DOCTOR", wardId);
        assignStaff(technicianId, "TECHNICIAN", wardId);
        assignStaff(outsiderId, "TECHNICIAN", otherWardId);
    }

    private void assignStaff(
            Long userId,
            String roleCode,
            Long targetWardId
    ) {

        Long roleId = jdbc.queryForObject(
                "SELECT id FROM roles WHERE code = ?",
                Long.class,
                roleCode
        );

        Long assignmentId = jdbc.queryForObject(
                """
                INSERT INTO staff_assignments
                    (user_id, hospital_id, role_id)
                VALUES (?, ?, ?)
                RETURNING id
                """,
                Long.class,
                userId,
                hospitalId,
                roleId
        );

        jdbc.update(
                """
                INSERT INTO staff_wards
                    (staff_assignment_id, ward_id, hospital_id)
                VALUES (?, ?, ?)
                """,
                assignmentId,
                targetWardId,
                hospitalId
        );
    }

    private MockHttpSession login(String username) throws Exception {

        MvcResult result = mockMvc.perform(
                        formLogin()
                                .user(username)
                                .password(PASSWORD)
                )
                .andExpect(authenticated())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest()
                        .getSession(false);

        assertNotNull(session);
        return session;
    }

    private Long createTaskAsDoctor() throws Exception {

        String json = """
                {
                    "targetWardId": %d,
                    "title": "Wykonać EKG",
                    "description": "Badanie kontrolne",
                    "targetRoles": ["TECHNICIAN"]
                }
                """.formatted(wardId);

        MvcResult result = mockMvc.perform(
                        post("/api/hospitals/{hospitalId}/tasks", hospitalId)
                                .session(login(doctorUsername))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.taskId").isNumber())
                .andReturn();

        Number id = com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.taskId"
        );

        return id.longValue();
    }

    // TEST 1 - zadanie utworzone i wykonane
    @Test
    void shouldCreateAndCompleteTaskWithHistory() throws Exception {

        Long taskId = createTaskAsDoctor();

        // Sprawdzamy zlecającego
        Long createdBy = jdbc.queryForObject(
                "SELECT created_by FROM tasks WHERE id = ?",
                Long.class,
                taskId
        );

        assertEquals(doctorId, createdBy);

        // Technik wykonuje zadanie
        mockMvc.perform(
                        post(
                                "/api/hospitals/{hospitalId}/tasks/{taskId}/complete",
                                hospitalId,
                                taskId
                        )
                                .session(login(technicianUsername))
                                .with(csrf())
                )
                .andExpect(status().isNoContent());

        // Sprawdzamy wykonawcę i status
        Long completedBy = jdbc.queryForObject(
                "SELECT completed_by FROM tasks WHERE id = ?",
                Long.class,
                taskId
        );

        String status = jdbc.queryForObject(
                "SELECT status FROM tasks WHERE id = ?",
                String.class,
                taskId
        );

        assertEquals(technicianId, completedBy);
        assertEquals("COMPLETED", status);

        Boolean hasCompletedAt = jdbc.queryForObject(
                """
                SELECT completed_at IS NOT NULL
                FROM tasks
                WHERE id = ?
                """,
                Boolean.class,
                taskId
        );

        assertEquals(Boolean.TRUE, hasCompletedAt);

        // Historia: OPEN i COMPLETED
        Integer historyCount = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM task_status_history
                WHERE task_id = ?
                """,
                Integer.class,
                taskId
        );

        assertEquals(2, historyCount);
    }

    // TEST 2 - pracownik z innego oddziału
    @Test
    void shouldRejectWorkerFromAnotherWard() throws Exception {

        Long taskId = createTaskAsDoctor();

        mockMvc.perform(
                        post(
                                "/api/hospitals/{hospitalId}/tasks/{taskId}/complete",
                                hospitalId,
                                taskId
                        )
                                .session(login(outsiderUsername))
                                .with(csrf())
                )
                .andExpect(status().isForbidden());

        String status = jdbc.queryForObject(
                "SELECT status FROM tasks WHERE id = ?",
                String.class,
                taskId
        );

        assertEquals("OPEN", status);
    }

    // TEST 3 - nie można zakończyć dwa razy
    @Test
    void shouldRejectCompletingTaskTwice() throws Exception {

        Long taskId = createTaskAsDoctor();

        MockHttpSession session = login(technicianUsername);

        mockMvc.perform(
                        post(
                                "/api/hospitals/{hospitalId}/tasks/{taskId}/complete",
                                hospitalId,
                                taskId
                        )
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        post(
                                "/api/hospitals/{hospitalId}/tasks/{taskId}/complete",
                                hospitalId,
                                taskId
                        )
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isConflict());

        Integer completedEvents = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM task_status_history
                WHERE task_id = ?
                  AND status = 'COMPLETED'
                """,
                Integer.class,
                taskId
        );

        assertEquals(1, completedEvents);
    }

    @Test
    void shouldShowCreatedTaskToDoctor() throws Exception {

        Long taskId = createTaskAsDoctor();

        mockMvc.perform(
                        get("/api/hospitals/{hospitalId}/tasks", hospitalId)
                                .session(login(doctorUsername))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(taskId))
                .andExpect(jsonPath("$[0].title").value("Wykonać EKG"))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    void shouldHideTaskFromAnotherWard() throws Exception {

        createTaskAsDoctor();

        mockMvc.perform(
                        get("/api/hospitals/{hospitalId}/tasks", hospitalId)
                                .session(login(outsiderUsername))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

}
