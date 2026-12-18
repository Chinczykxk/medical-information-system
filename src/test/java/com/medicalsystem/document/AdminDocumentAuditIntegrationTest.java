package com.medicalsystem.document;

import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminDocumentAuditIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserService userService;

    private Long hospitalA;
    private Long hospitalB;
    private Long patientId;
    private Long stayId;
    private Long documentId;

    private String adminUsername;
    private String doctorUsername;

    // Klucz wyłącznie do testów, niezależny od prawdziwego klucza AES.
    @DynamicPropertySource
    static void configureEncryption(DynamicPropertyRegistry registry) {

        byte[] testKey = new byte[32];
        Arrays.fill(testKey, (byte) 7);

        registry.add(
                "MEDIFLOW_DOCUMENTS_KEY",
                () -> Base64.getEncoder().encodeToString(testKey)
        );
    }

    // Przygotowanie fikcyjnych danych w testowej bazie PostgreSQL.
    @BeforeEach
    void prepareData() {

        String suffix = UUID.randomUUID()
                .toString()
                .substring(0, 8);

        hospitalA = jdbc.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, 'Adres testowy')
                RETURNING id
                """,
                Long.class,
                "Szpital A " + suffix
        );

        hospitalB = jdbc.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, 'Adres testowy')
                RETURNING id
                """,
                Long.class,
                "Szpital B " + suffix
        );

        Long wardId = jdbc.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, 'Kardiologia')
                RETURNING id
                """,
                Long.class,
                hospitalA
        );

        // Przygotowanie administratora i lekarza.
        adminUsername = "admin_audit_" + suffix;
        doctorUsername = "doctor_audit_" + suffix;

        Long adminId = userService.createUser(
                adminUsername,
                "BezpieczneHaslo123!",
                "Adam",
                "Administrator"
        );

        Long doctorId = userService.createUser(
                doctorUsername,
                "BezpieczneHaslo123!",
                "Jan",
                "Lekarz"
        );

        jdbc.update(
                """
                INSERT INTO staff_assignments
                    (user_id, hospital_id, role_id)
                SELECT ?, ?, id
                FROM roles
                WHERE code = 'ADMIN'
                """,
                adminId,
                hospitalA
        );

        jdbc.update(
                """
                INSERT INTO staff_assignments
                    (user_id, hospital_id, role_id)
                SELECT ?, ?, id
                FROM roles
                WHERE code = 'DOCTOR'
                """,
                doctorId,
                hospitalA
        );

        // Fikcyjny pacjent.
        patientId = jdbc.queryForObject(
                """
                INSERT INTO patients
                    (first_name, last_name, date_of_birth)
                VALUES ('Piotr', 'Testowy', DATE '1990-01-01')
                RETURNING id
                """,
                Long.class
        );

        // Hospitalizacja pacjenta w szpitalu A.
        stayId = jdbc.queryForObject(
                """
                INSERT INTO hospital_stays
                    (patient_id, hospital_id, home_ward_id, admitted_at)
                VALUES (?, ?, ?, CURRENT_TIMESTAMP)
                RETURNING id
                """,
                Long.class,
                patientId,
                hospitalA,
                wardId
        );

        // Dokument testowy - zapisujemy wyłącznie fikcyjne metadane.
        // Plik na dysku nie jest potrzebny do testowania audytu.
        documentId = jdbc.queryForObject(
                """
                INSERT INTO medical_documents (
                    patient_id,
                    hospital_id,
                    hospital_stay_id,
                    original_filename,
                    storage_key,
                    content_type,
                    file_size_bytes,
                    document_type,
                    uploaded_by,
                    title,
                    origin,
                    visible_to_patient,
                    status
                )
                VALUES (
                    ?, ?, ?,
                    'badania.pdf',
                    ?,
                    'application/pdf',
                    100,
                    'LAB_RESULT',
                    ?,
                    'Wyniki badań',
                    'HOSPITAL',
                    TRUE,
                    'ACTIVE'
                )
                RETURNING id
                """,
                Long.class,
                patientId,
                hospitalA,
                stayId,
                UUID.randomUUID() + ".pdf",
                doctorId
        );
    }

    // TEST 1 - administrator widzi dokument ze swojego szpitala.
    @Test
    void shouldAllowAdminToViewDocumentAudit() throws Exception {

        mockMvc.perform(
                        get(
                                "/api/hospitals/{hospitalId}/admin/document-audit",
                                hospitalA
                        )
                                .with(user(adminUsername))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].documentId").value(documentId))
                .andExpect(jsonPath("$[0].hospitalId").value(hospitalA))
                .andExpect(jsonPath("$[0].patientId").value(patientId))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].uploadedByName").value("Jan Lekarz"));
    }

    // TEST 2 - lekarz nie może otworzyć audytu administratora.
    @Test
    void shouldRejectDoctorAccessToAudit() throws Exception {

        mockMvc.perform(
                        get(
                                "/api/hospitals/{hospitalId}/admin/document-audit",
                                hospitalA
                        )
                                .with(user(doctorUsername))
                )
                .andExpect(status().isForbidden());
    }

    // TEST 3 - administrator szpitala A nie widzi audytu szpitala B.
    @Test
    void shouldRejectAdminFromAnotherHospital() throws Exception {

        mockMvc.perform(
                        get(
                                "/api/hospitals/{hospitalId}/admin/document-audit",
                                hospitalB
                        )
                                .with(user(adminUsername))
                )
                .andExpect(status().isForbidden());
    }

    // TEST 4 - audyt pokazuje wycofanie dokumentu i jego powód.
    @Test
    void shouldShowWithdrawnDocumentHistory() throws Exception {

        Long doctorId = jdbc.queryForObject(
                "SELECT id FROM users WHERE username = ?",
                Long.class,
                doctorUsername
        );

        jdbc.update(
                """
                UPDATE medical_documents
                SET status = 'WITHDRAWN',
                    withdrawn_at = CURRENT_TIMESTAMP,
                    withdrawn_by = ?,
                    withdrawal_reason = 'Dokument dodany omylkowo'
                WHERE id = ?
                """,
                doctorId,
                documentId
        );

        mockMvc.perform(
                        get(
                                "/api/hospitals/{hospitalId}/admin/document-audit",
                                hospitalA
                        )
                                .with(user(adminUsername))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("WITHDRAWN"))
                .andExpect(jsonPath("$[0].withdrawnByName").value("Jan Lekarz"))
                .andExpect(jsonPath("$[0].withdrawalReason")
                        .value("Dokument dodany omylkowo"))
                .andExpect(jsonPath("$[0].withdrawnAt").exists());
    }
}