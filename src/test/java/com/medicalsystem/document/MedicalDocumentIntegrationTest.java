package com.medicalsystem.document;

import com.jayway.jsonpath.JsonPath;
import com.medicalsystem.user.UserService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MedicalDocumentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private UserService userService;

    @Autowired
    private DocumentStorageService storageService;

    // Zapamiętujemy pliki utworzone podczas testów.
    private final List<String> createdStorageKeys = new ArrayList<>();

    // Oddzielny magazyn dokumentów testowych.
    private static final Path TEST_STORAGE = Path.of(
            System.getProperty("java.io.tmpdir"),
            "mediflow-documents-test-" + UUID.randomUUID()
    );

    // Klucz AES używany tylko przez testy.
    @DynamicPropertySource
    static void configureTestProperties(DynamicPropertyRegistry registry) {

        byte[] key = new byte[32];
        Arrays.fill(key, (byte) 7);

        registry.add(
                "MEDIFLOW_DOCUMENTS_KEY",
                () -> Base64.getEncoder().encodeToString(key)
        );

        registry.add(
                "mediflow.documents.storage-path",
                () -> TEST_STORAGE.toString()
        );
    }

    // Dane potrzebne do testowania uprawnień.
    private record TestData(
            Long hospitalId,
            Long wardId,
            Long stayId,
            Long patientId,
            String doctorUsername,
            String adminUsername,
            String patientUsername
    ) {}

    // Przygotowanie fikcyjnego szpitala, oddziału i użytkowników.
    private TestData prepareData() {

        String suffix = UUID.randomUUID()
                .toString()
                .substring(0, 8);

        Long hospitalId = jdbc.queryForObject(
                """
                INSERT INTO hospitals (name, address)
                VALUES (?, 'Adres testowy')
                RETURNING id
                """,
                Long.class,
                "Szpital dokumentow " + suffix
        );

        Long wardId = jdbc.queryForObject(
                """
                INSERT INTO wards (hospital_id, name)
                VALUES (?, 'Kardiologia')
                RETURNING id
                """,
                Long.class,
                hospitalId
        );

        String doctorUsername = "doctor_doc_" + suffix;
        String adminUsername = "admin_doc_" + suffix;
        String patientUsername = "patient_doc_" + suffix;

        Long doctorId = userService.createUser(
                doctorUsername,
                "BezpieczneHaslo123!",
                "Jan",
                "Lekarz"
        );

        Long adminId = userService.createUser(
                adminUsername,
                "BezpieczneHaslo123!",
                "Anna",
                "Administrator"
        );

        Long patientUserId = userService.createUser(
                patientUsername,
                "BezpieczneHaslo123!",
                "Adam",
                "Pacjent"
        );

        // Lekarz jest przypisany do szpitala.
        Long assignmentId = jdbc.queryForObject(
                """
                INSERT INTO staff_assignments
                    (user_id, hospital_id, role_id)
                SELECT ?, ?, id
                FROM roles
                WHERE code = 'DOCTOR'
                RETURNING id
                """,
                Long.class,
                doctorId,
                hospitalId
        );

        // Lekarz pracuje na kardiologii.
        jdbc.update(
                """
                INSERT INTO staff_wards
                    (staff_assignment_id, ward_id, hospital_id)
                VALUES (?, ?, ?)
                """,
                assignmentId,
                wardId,
                hospitalId
        );

        // Administrator ma rolę ADMIN w tym samym szpitalu.
        jdbc.update(
                """
                INSERT INTO staff_assignments
                    (user_id, hospital_id, role_id)
                SELECT ?, ?, id
                FROM roles
                WHERE code = 'ADMIN'
                """,
                adminId,
                hospitalId
        );

        // Pacjent ma konto powiązane z konkretną kartoteką.
        Long patientId = jdbc.queryForObject(
                """
                INSERT INTO patients
                    (user_id, first_name, last_name)
                VALUES (?, 'Adam', 'Pacjent')
                RETURNING id
                """,
                Long.class,
                patientUserId
        );

        Long stayId = jdbc.queryForObject(
                """
                INSERT INTO hospital_stays
                    (patient_id, hospital_id, home_ward_id, admitted_at)
                VALUES (?, ?, ?, CURRENT_TIMESTAMP)
                RETURNING id
                """,
                Long.class,
                patientId,
                hospitalId,
                wardId
        );

        return new TestData(
                hospitalId,
                wardId,
                stayId,
                patientId,
                doctorUsername,
                adminUsername,
                patientUsername
        );
    }

    // Przykładowy dokument PDF o prawidłowej sygnaturze.
    private byte[] examplePdf() {

        return """
                %PDF-1.4
                1 0 obj
                << /Type /Catalog >>
                endobj
                %%EOF
                """.getBytes(StandardCharsets.US_ASCII);
    }

    // Dodanie dokumentu przez API i zwrócenie jego ID.
    private Long uploadDocument(
            TestData data,
            String username,
            boolean visibleToPatient
    ) throws Exception {

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "wyniki.pdf",
                "application/pdf",
                examplePdf()
        );

        MvcResult result = mockMvc.perform(
                        multipart(
                                "/api/hospitals/{hospitalId}/patients/{patientId}/documents",
                                data.hospitalId(),
                                data.patientId()
                        )
                                .file(file)
                                .param("hospitalStayId", data.stayId().toString())
                                .param("title", "Wyniki badan")
                                .param("documentType", "LAB_RESULT")
                                .param(
                                        "visibleToPatient",
                                        Boolean.toString(visibleToPatient)
                                )
                                .with(user(username))
                                .with(csrf())
                )
                .andExpect(status().isCreated())
                .andReturn();

        Number id = JsonPath.read(
                result.getResponse().getContentAsString(),
                "$.documentId"
        );

        Long documentId = id.longValue();

        String storageKey = jdbc.queryForObject(
                "SELECT storage_key FROM medical_documents WHERE id = ?",
                String.class,
                documentId
        );

        createdStorageKeys.add(storageKey);

        return documentId;
    }

    // TEST 1 - lekarz dodaje zaszyfrowany dokument.
    @Test
    void shouldEncryptUploadedDocument() throws Exception {

        TestData data = prepareData();

        Long documentId = uploadDocument(
                data,
                data.doctorUsername(),
                true
        );

        String storageKey = jdbc.queryForObject(
                "SELECT storage_key FROM medical_documents WHERE id = ?",
                String.class,
                documentId
        );

        assertTrue(storageKey.endsWith(".enc"));

        byte[] savedBytes = Files.readAllBytes(
                TEST_STORAGE.resolve(storageKey)
        );

        // Zaszyfrowany plik nie może być identyczny z PDF.
        assertFalse(Arrays.equals(examplePdf(), savedBytes));

        // Nagłówek naszego formatu szyfrowania.
        assertArrayEquals(
                "MDF1".getBytes(StandardCharsets.US_ASCII),
                Arrays.copyOfRange(savedBytes, 0, 4)
        );
    }

    // TEST 2 - pacjent pobiera własny udostępniony PDF.
    @Test
    void shouldAllowPatientToDownloadOwnDocument() throws Exception {

        TestData data = prepareData();

        Long documentId = uploadDocument(
                data,
                data.doctorUsername(),
                true
        );

        mockMvc.perform(
                        get("/api/patient/me/documents/{id}/download",
                                documentId)
                                .with(user(data.patientUsername()))
                )
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(examplePdf()));
    }

    // TEST 3 - administrator nie może dodawać dokumentów.
    @Test
    void shouldRejectAdminUploadingDocument() throws Exception {

        TestData data = prepareData();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "wyniki.pdf",
                "application/pdf",
                examplePdf()
        );

        mockMvc.perform(
                        multipart(
                                "/api/hospitals/{hospitalId}/patients/{patientId}/documents",
                                data.hospitalId(),
                                data.patientId()
                        )
                                .file(file)
                                .param("hospitalStayId", data.stayId().toString())
                                .param("title", "Wyniki badan")
                                .param("documentType", "LAB_RESULT")
                                .param("visibleToPatient", "true")
                                .with(user(data.adminUsername()))
                                .with(csrf())
                )
                .andExpect(status().isForbidden());

        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM medical_documents
                WHERE hospital_stay_id = ?
                """,
                Integer.class,
                data.stayId()
        );

        assertEquals(0, count);
    }

    // TEST 4 - dokument wewnętrzny nie jest widoczny pacjentowi.
    @Test
    void shouldHideInternalDocumentFromPatient() throws Exception {

        TestData data = prepareData();

        Long documentId = uploadDocument(
                data,
                data.doctorUsername(),
                false
        );

        mockMvc.perform(
                        get("/api/patient/me/documents/{id}/download",
                                documentId)
                                .with(user(data.patientUsername()))
                )
                .andExpect(status().isNotFound());
    }

    // TEST 5 - lekarz może wycofać błędny dokument.
    @Test
    void shouldWithdrawDocumentAndBlockDownload() throws Exception {

        TestData data = prepareData();

        Long documentId = uploadDocument(
                data,
                data.doctorUsername(),
                true
        );

        String withdrawalJson = """
                {
                    "reason": "Dokument dodany omylkowo"
                }
                """;

        mockMvc.perform(
                        post(
                                "/api/hospitals/{hospitalId}/patients/{patientId}/documents/{documentId}/withdraw",
                                data.hospitalId(),
                                data.patientId(),
                                documentId
                        )
                                .with(user(data.doctorUsername()))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(withdrawalJson)
                )
                .andExpect(status().isNoContent());

        String status = jdbc.queryForObject(
                "SELECT status FROM medical_documents WHERE id = ?",
                String.class,
                documentId
        );

        assertEquals("WITHDRAWN", status);

        // Pacjent nie może już pobrać wycofanego dokumentu.
        mockMvc.perform(
                        get("/api/patient/me/documents/{id}/download",
                                documentId)
                                .with(user(data.patientUsername()))
                )
                .andExpect(status().isNotFound());

        // Ponowne wycofanie powinno zostać odrzucone.
        mockMvc.perform(
                        post(
                                "/api/hospitals/{hospitalId}/patients/{patientId}/documents/{documentId}/withdraw",
                                data.hospitalId(),
                                data.patientId(),
                                documentId
                        )
                                .with(user(data.doctorUsername()))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(withdrawalJson)
                )
                .andExpect(status().isConflict());
    }

    // Usuwamy testowe pliki z dysku.
    // Dane PostgreSQL są wycofywane przez @Transactional.
    @AfterEach
    void cleanupFiles() {

        for (String storageKey : createdStorageKeys) {
            storageService.deleteOrphan(storageKey);
        }

        createdStorageKeys.clear();
    }
    // TEST 6 - pacjent nie może pobrać dokumentu innego pacjenta.
    @Test
    void shouldRejectAccessToAnotherPatientsDocument() throws Exception {

        TestData data = prepareData();

        // Lekarz dodaje dokument pacjentowi A.
        Long documentId = uploadDocument(
                data,
                data.doctorUsername(),
                true
        );

        // Tworzymy drugiego pacjenta z osobnym kontem.
        String otherUsername = "patient_other_" +
                UUID.randomUUID().toString().substring(0, 8);

        Long otherUserId = userService.createUser(
                otherUsername,
                "BezpieczneHaslo123!",
                "Piotr",
                "Inny"
        );

        jdbc.update(
                """
                INSERT INTO patients
                    (user_id, first_name, last_name)
                VALUES (?, 'Piotr', 'Inny')
                """,
                otherUserId
        );

        // Pacjent B próbuje pobrać dokument pacjenta A.
        mockMvc.perform(
                        get(
                                "/api/patient/me/documents/{id}/download",
                                documentId
                        )
                                .with(user(otherUsername))
                )
                .andExpect(status().isNotFound());

        // Pacjent B nie powinien również widzieć go na liście.
        mockMvc.perform(
                        get("/api/patient/me/documents")
                                .with(user(otherUsername))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}