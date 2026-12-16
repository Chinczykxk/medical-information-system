package com.medicalsystem.document;

import com.medicalsystem.security.HospitalAccessService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class MedicalDocumentService {

    private final JdbcTemplate jdbc;
    private final HospitalAccessService hospitalAccessService;
    private final DocumentStorageService storageService;
    private final TransactionTemplate transactionTemplate;

    // Połączenie z bazą, uprawnieniami i magazynem plików
    public MedicalDocumentService(
            JdbcTemplate jdbc,
            HospitalAccessService hospitalAccessService,
            DocumentStorageService storageService,
            TransactionTemplate transactionTemplate
    ) {
        this.jdbc = jdbc;
        this.hospitalAccessService = hospitalAccessService;
        this.storageService = storageService;
        this.transactionTemplate = transactionTemplate;
    }

    // Dane dokumentu zwracane do React
    public record DocumentView(
            Long id,
            Long patientId,
            Long hospitalId,
            Long hospitalStayId,
            String title,
            String documentType,
            String originalFilename,
            String contentType,
            long fileSizeBytes,
            boolean visibleToPatient,
            OffsetDateTime uploadedAt
    ) {}

    // Dane potrzebne do pobrania pliku
    public record DocumentDownload(
            String filename,
            String contentType,
            byte[] content
    ) {}

    // Sprawdzenie uprawnień lekarza do hospitalizacji
    private void requireDoctorAccess(
            String username,
            Long hospitalId,
            Long patientId,
            Long stayId
    ) {

        if (!hospitalAccessService.hasActiveHospitalAccess(
                username,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak dostępu do szpitala"
            );
        }

        Boolean allowed = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM hospital_stays hs

                    JOIN users u
                      ON u.username = ?
                     AND u.active = TRUE

                    JOIN staff_assignments sa
                      ON sa.user_id = u.id
                     AND sa.hospital_id = hs.hospital_id
                     AND sa.active = TRUE

                    JOIN roles r
                      ON r.id = sa.role_id

                    JOIN staff_wards sw
                      ON sw.staff_assignment_id = sa.id
                     AND sw.hospital_id = hs.hospital_id

                    WHERE hs.id = ?
                      AND hs.patient_id = ?
                      AND hs.hospital_id = ?

                      AND r.code IN (
                          'DOCTOR',
                          'HEAD_DOCTOR'
                      )

                      AND sw.ward_id = hs.home_ward_id
                )
                """,
                Boolean.class,
                username,
                stayId,
                patientId,
                hospitalId
        );

        if (!Boolean.TRUE.equals(allowed)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak dostępu do dokumentacji pacjenta"
            );
        }
    }

    // Pobranie ID zalogowanego użytkownika
    private Long requireUserId(String username) {

        List<Long> users = jdbc.queryForList(
                """
                SELECT id
                FROM users
                WHERE username = ?
                  AND active = TRUE
                """,
                Long.class,
                username
        );

        if (users.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Nieaktywne konto"
            );
        }

        return users.get(0);
    }

    // Sprawdzenie właściciela dokumentacji
    private Long requirePatientId(String username) {

        List<Long> patients = jdbc.queryForList(
                """
                SELECT p.id
                FROM patients p
                JOIN users u
                  ON u.id = p.user_id
                WHERE u.username = ?
                  AND u.active = TRUE
                """,
                Long.class,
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

    // Dodanie dokumentu medycznego przez lekarza
    public Long uploadDocument(
            String username,
            Long hospitalId,
            Long patientId,
            Long stayId,
            String title,
            String documentType,
            boolean visibleToPatient,
            MultipartFile file
    ) {

        // Sprawdzenie dostępu przed zapisem pliku
        requireDoctorAccess(
                username,
                hospitalId,
                patientId,
                stayId
        );

        if (title == null
                || title.isBlank()
                || title.length() > 200) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy tytuł dokumentu"
            );
        }

        if (documentType == null
                || !List.of(
                "LAB_RESULT",
                "DISCHARGE_SUMMARY",
                "MEDICAL_REPORT",
                "OTHER"
        ).contains(documentType)) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy rodzaj dokumentu"
            );
        }

        Long userId = requireUserId(username);

        // Zapisanie pliku na dysku
        DocumentStorageService.StoredFile stored =
                storageService.save(file);

        try {

            // Zapis metadanych w transakcji PostgreSQL
            return transactionTemplate.execute(status -> {

                Long documentId = jdbc.queryForObject(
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
                            ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, 'HOSPITAL', ?, 'ACTIVE'
                        )
                        RETURNING id
                        """,
                        Long.class,
                        patientId,
                        hospitalId,
                        stayId,
                        title.trim(),
                        documentType,
                        stored.originalFilename(),
                        stored.storageKey(),
                        stored.contentType(),
                        stored.fileSizeBytes(),
                        userId,
                        visibleToPatient
                );

                return documentId;
            });

        } catch (RuntimeException error) {

            // Usunięcie pliku po nieudanym zapisie w bazie
            try {
                storageService.deleteOrphan(stored.storageKey());
            } catch (RuntimeException cleanupError) {
                error.addSuppressed(cleanupError);
            }

            throw error;
        }
    }

    // Pobranie dokumentów pacjenta przez lekarza
    public List<DocumentView> getPatientDocuments(
            String username,
            Long hospitalId,
            Long patientId,
            Long stayId
    ) {

        requireDoctorAccess(
                username,
                hospitalId,
                patientId,
                stayId
        );

        return jdbc.query(
                """
                SELECT
                    id,
                    patient_id,
                    hospital_id,
                    hospital_stay_id,
                    title,
                    document_type,
                    original_filename,
                    content_type,
                    file_size_bytes,
                    visible_to_patient,
                    uploaded_at
                FROM medical_documents
                WHERE hospital_id = ?
                  AND patient_id = ?
                  AND hospital_stay_id = ?
                  AND status = 'ACTIVE'
                ORDER BY uploaded_at DESC, id DESC
                """,
                (rs, rowNum) -> mapDocument(rs),
                hospitalId,
                patientId,
                stayId
        );
    }

    // Pobranie własnych udostępnionych dokumentów pacjenta
    public List<DocumentView> getMyDocuments(String username) {

        Long patientId = requirePatientId(username);

        return jdbc.query(
                """
                SELECT
                    id,
                    patient_id,
                    hospital_id,
                    hospital_stay_id,
                    title,
                    document_type,
                    original_filename,
                    content_type,
                    file_size_bytes,
                    visible_to_patient,
                    uploaded_at
                FROM medical_documents
                WHERE patient_id = ?
                  AND visible_to_patient = TRUE
                  AND status = 'ACTIVE'
                ORDER BY uploaded_at DESC, id DESC
                """,
                (rs, rowNum) -> mapDocument(rs),
                patientId
        );
    }

    // Pobranie zawartości dokumentu przez właściciela
    public DocumentDownload downloadMyDocument(
            String username,
            Long documentId
    ) {

        Long patientId = requirePatientId(username);

        List<DocumentDownload> documents = jdbc.query(
                """
                SELECT
                    original_filename,
                    content_type,
                    storage_key
                FROM medical_documents
                WHERE id = ?
                  AND patient_id = ?
                  AND visible_to_patient = TRUE
                  AND status = 'ACTIVE'
                """,
                (rs, rowNum) -> new DocumentDownload(
                        rs.getString("original_filename"),
                        rs.getString("content_type"),
                        storageService.read(
                                rs.getString("storage_key")
                        )
                ),
                documentId,
                patientId
        );

        if (documents.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Dokument nie istnieje lub nie jest udostępniony"
            );
        }

        return documents.get(0);
    }

    // Zamiana danych PostgreSQL na obiekt dokumentu
    private DocumentView mapDocument(
            java.sql.ResultSet rs
    ) throws java.sql.SQLException {

        return new DocumentView(
                rs.getLong("id"),
                rs.getLong("patient_id"),
                rs.getLong("hospital_id"),
                rs.getObject("hospital_stay_id", Long.class),
                rs.getString("title"),
                rs.getString("document_type"),
                rs.getString("original_filename"),
                rs.getString("content_type"),
                rs.getLong("file_size_bytes"),
                rs.getBoolean("visible_to_patient"),
                rs.getObject(
                        "uploaded_at",
                        OffsetDateTime.class
                )
        );
    }
    // Wycofanie błędnie dodanego dokumentu medycznego
    public void withdrawDocument(
            String username,
            Long hospitalId,
            Long patientId,
            Long documentId,
            String reason
    ) {

        // Sprawdzenie powodu wycofania
        if (reason == null
                || reason.isBlank()
                || reason.trim().length() > 500) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Podaj powód wycofania dokumentu (maks. 500 znaków)"
            );
        }

        // Pobranie hospitalizacji powiązanej z dokumentem
        List<Long> stayIds = jdbc.queryForList(
                """
                SELECT hospital_stay_id
                FROM medical_documents
                WHERE id = ?
                  AND hospital_id = ?
                  AND patient_id = ?
                  AND origin = 'HOSPITAL'
                  AND hospital_stay_id IS NOT NULL
                """,
                Long.class,
                documentId,
                hospitalId,
                patientId
        );

        if (stayIds.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Nie znaleziono dokumentu"
            );
        }

        Long stayId = stayIds.get(0);

        // Sprawdzenie uprawnień lekarza do hospitalizacji
        requireDoctorAccess(
                username,
                hospitalId,
                patientId,
                stayId
        );

        // Pobranie identyfikatora osoby wycofującej
        Long userId = requireUserId(username);

        // Aktualizacja statusu i zapis informacji o wycofaniu
        int updated = jdbc.update(
                """
                UPDATE medical_documents
                SET status = 'WITHDRAWN',
                    withdrawn_at = CURRENT_TIMESTAMP,
                    withdrawn_by = ?,
                    withdrawal_reason = ?
                WHERE id = ?
                  AND hospital_id = ?
                  AND patient_id = ?
                  AND hospital_stay_id = ?
                  AND origin = 'HOSPITAL'
                  AND status = 'ACTIVE'
                """,
                userId,
                reason.trim(),
                documentId,
                hospitalId,
                patientId,
                stayId
        );

        // Sprawdzenie, czy dokument faktycznie wycofano
        if (updated == 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Dokument został już wycofany"
            );
        }
    }
}