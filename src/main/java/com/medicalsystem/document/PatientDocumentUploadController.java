
package com.medicalsystem.document;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
public class PatientDocumentUploadController {

    private final JdbcTemplate jdbc;
    private final DocumentStorageService storageService;
    private final TransactionTemplate transactionTemplate;

    public PatientDocumentUploadController(
            JdbcTemplate jdbc,
            DocumentStorageService storageService,
            TransactionTemplate transactionTemplate
    ) {
        this.jdbc = jdbc;
        this.storageService = storageService;
        this.transactionTemplate = transactionTemplate;
    }

    // Odpowiedź po zapisaniu dokumentu
    public record UploadResponse(
            Long documentId
    ) {}

    // Powiązanie konta z pacjentem
    private record PatientIdentity(
            Long patientId,
            Long userId
    ) {}

    // Ustalenie tożsamości pacjenta
    // na podstawie zalogowanego użytkownika
    private PatientIdentity requirePatient(
            String username
    ) {

        List<PatientIdentity> patients = jdbc.query(
                """
                SELECT
                    p.id AS patient_id,
                    u.id AS user_id

                FROM patients p

                JOIN users u
                  ON u.id = p.user_id

                WHERE u.username = ?
                  AND u.active = TRUE
                """,
                (rs, rowNum) -> new PatientIdentity(
                        rs.getLong("patient_id"),
                        rs.getLong("user_id")
                ),
                username
        );

        if (patients.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Konto nie jest powiązane z pacjentem"
            );
        }

        return patients.get(0);
    }

    // Pacjent przesyła własny skan dokumentu
    @PostMapping(
            value = "/api/patient/me/documents",
            consumes = "multipart/form-data"
    )
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse uploadMyDocument(
            @RequestParam("title") String title,
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {

        // Walidacja tytułu dokumentu
        String cleanTitle = title == null
                ? ""
                : title.trim();

        if (cleanTitle.isEmpty()
                || cleanTitle.length() > 200) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Tytuł musi zawierać od 1 do 200 znaków"
            );
        }

        // Pacjent nie podaje swojego ID w żądaniu
        PatientIdentity patient = requirePatient(
                authentication.getName()
        );

        // Zapis pliku istniejącym magazynem.
        // W lokalnej wersji MediFlow magazyn używa AES-256-GCM.
        DocumentStorageService.StoredFile stored =
                storageService.save(file);

        try {

            // Zapis metadanych dokumentu w PostgreSQL
            Long documentId = transactionTemplate.execute(
                    status -> jdbc.queryForObject(
                            """
                            INSERT INTO medical_documents (
                                patient_id,
                                hospital_id,
                                hospital_stay_id,
                                title,
                                document_type,
                                original_filename,
                                storage_key,
                                content_type,
                                file_size_bytes,
                                uploaded_by,
                                origin,
                                visible_to_patient,
                                status
                            )
                            VALUES (
                                ?,
                                NULL,
                                NULL,
                                ?,
                                'OTHER',
                                ?,
                                ?,
                                ?,
                                ?,
                                ?,
                                'PATIENT',
                                TRUE,
                                'ACTIVE'
                            )
                            RETURNING id
                            """,
                            Long.class,
                            patient.patientId(),
                            cleanTitle,
                            stored.originalFilename(),
                            stored.storageKey(),
                            stored.contentType(),
                            stored.fileSizeBytes(),
                            patient.userId()
                    )
            );

            return new UploadResponse(documentId);

        } catch (RuntimeException error) {

            // Jeżeli zapis metadanych się nie powiedzie,
            // usuwamy wyłącznie osierocony plik.
            try {
                storageService.deleteOrphan(
                        stored.storageKey()
                );

            } catch (RuntimeException cleanupError) {
                error.addSuppressed(cleanupError);
            }

            throw error;
        }
    }
}
