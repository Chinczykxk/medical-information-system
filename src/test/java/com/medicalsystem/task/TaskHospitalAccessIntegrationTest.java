
package com.medicalsystem.task;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TaskHospitalAccessIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void shouldBlockAccessToTasksFromAnotherHospital()
            throws Exception {

        // Tworzymy dwa fikcyjne szpitale.
        Long ownHospitalId = jdbc.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES ('Szpital A - BOLA', 'Adres testowy A')
                RETURNING id
                """,
                Long.class
        );

        Long otherHospitalId = jdbc.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES ('Szpital B - BOLA', 'Adres testowy B')
                RETURNING id
                """,
                Long.class
        );

        // Unikalny login zapobiega kolizji z innymi testami.
        String username = "bola_" +
                UUID.randomUUID().toString().substring(0, 8);

        Long userId = jdbc.queryForObject(
                """
                INSERT INTO users
                    (username, email, password_hash,
                     first_name, last_name)
                VALUES (?, NULL, ?, 'Lekarz', 'Testowy')
                RETURNING id
                """,
                Long.class,
                username,
                "test-only-password-hash"
        );

        // Lekarz jest przypisany WYŁĄCZNIE do szpitala A.
        jdbc.update(
                """
                INSERT INTO staff_assignments
                    (user_id, hospital_id, role_id)
                SELECT ?, ?, id
                FROM roles
                WHERE code = 'DOCTOR'
                """,
                userId,
                ownHospitalId
        );

        // TEST POZYTYWNY:Lekarz może odczytać listę z własnego szpitala.
        mockMvc.perform(
                get("/api/hospitals/{hospitalId}/tasks",
                        ownHospitalId)
                        .with(user(username))
        ).andExpect(status().isOk());

        // TEST NEGATYWNY (BOLA):Zmiana hospitalId nie może dać dostępu
        // do zadań innego szpitala.
        mockMvc.perform(
                get("/api/hospitals/{hospitalId}/tasks",
                        otherHospitalId)
                        .with(user(username))
        ).andExpect(status().isForbidden());
    }
}
