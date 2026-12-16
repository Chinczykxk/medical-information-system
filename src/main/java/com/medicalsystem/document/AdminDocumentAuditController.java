package com.medicalsystem.document;

import com.medicalsystem.security.HospitalAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
public class AdminDocumentAuditController {

    private final JdbcTemplate jdbc;
    private final HospitalAccessService hospitalAccessService;

    // Wstrzyknięcie zależności
    public AdminDocumentAuditController(
            JdbcTemplate jdbc,
            HospitalAccessService hospitalAccessService
    ) {
        this.jdbc = jdbc;
        this.hospitalAccessService = hospitalAccessService;
    }

    // Dane historii dokumentu zwracane administratorowi
    public record DocumentAuditView(
            Long documentId,
            Long hospitalId,
            Long patientId,
            Long hospitalStayId,
            String status,
            OffsetDateTime uploadedAt,
            Long uploadedBy,
            String uploadedByName,
            OffsetDateTime withdrawnAt,
            Long withdrawnBy,
            String withdrawnByName,
            String withdrawalReason
    ) {}

    // Historia operacji na dokumentach w wybranym szpitalu
    @GetMapping("/api/hospitals/{hospitalId}/admin/document-audit")
    public List<DocumentAuditView> getDocumentAudit(
            @PathVariable Long hospitalId,
            Authentication authentication
    ) {

        // Walidacja identyfikatora szpitala
        if (hospitalId == null || hospitalId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy identyfikator szpitala"
            );
        }

        // Sprawdzenie roli administratora w konkretnym szpitalu
        if (!hospitalAccessService.isHospitalAdmin(
                authentication.getName(),
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Dostęp wyłącznie dla administratora szpitala"
            );
        }

        // Pobranie historii dokumentów bez zawartości plików
        return jdbc.query(
                """
                SELECT
                    md.id AS document_id,
                    md.hospital_id,
                    md.patient_id,
                    md.hospital_stay_id,
                    md.status,
                    md.uploaded_at,
                    md.uploaded_by,

                    uploader.first_name || ' ' ||
                    uploader.last_name AS uploaded_by_name,

                    md.withdrawn_at,
                    md.withdrawn_by,

                    CASE
                        WHEN withdrawer.id IS NOT NULL
                        THEN withdrawer.first_name || ' ' ||
                             withdrawer.last_name
                        ELSE NULL
                    END AS withdrawn_by_name,

                    md.withdrawal_reason

                FROM medical_documents md

                JOIN users uploader
                  ON uploader.id = md.uploaded_by

                LEFT JOIN users withdrawer
                  ON withdrawer.id = md.withdrawn_by

                WHERE md.hospital_id = ?

                ORDER BY
                    md.uploaded_at DESC,
                    md.id DESC

                LIMIT 200
                """,

                (rs, rowNum) -> new DocumentAuditView(
                        rs.getLong("document_id"),
                        rs.getLong("hospital_id"),
                        rs.getLong("patient_id"),
                        rs.getObject(
                                "hospital_stay_id",
                                Long.class
                        ),
                        rs.getString("status"),
                        rs.getObject(
                                "uploaded_at",
                                OffsetDateTime.class
                        ),
                        rs.getLong("uploaded_by"),
                        rs.getString("uploaded_by_name"),
                        rs.getObject(
                                "withdrawn_at",
                                OffsetDateTime.class
                        ),
                        rs.getObject(
                                "withdrawn_by",
                                Long.class
                        ),
                        rs.getString("withdrawn_by_name"),
                        rs.getString("withdrawal_reason")
                ),

                hospitalId
        );
    }
}