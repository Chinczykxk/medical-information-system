
package com.medicalsystem.document;

import jakarta.validation.constraints.Positive;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
public class MedicalDocumentController {

    private final MedicalDocumentService documentService;

    // Wstrzyknięcie serwisu dokumentacji medycznej
    public MedicalDocumentController(
            MedicalDocumentService documentService
    ) {
        this.documentService = documentService;
    }

    // Dane zwracane po dodaniu dokumentu
    public record CreateDocumentResponse(
            Long documentId
    ) {}

    // Dane wymagane do wycofania dokumentu
    public record WithdrawDocumentRequest(
            String reason
    ) {}

    // Dodanie dokumentu medycznego przez lekarza
    @PostMapping(
            value = "/api/hospitals/{hospitalId}/patients/{patientId}/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @ResponseStatus(HttpStatus.CREATED)
    public CreateDocumentResponse uploadDocument(
            @PathVariable @Positive Long hospitalId,
            @PathVariable @Positive Long patientId,

            @RequestParam @Positive Long hospitalStayId,
            @RequestParam String title,
            @RequestParam String documentType,

            @RequestParam(defaultValue = "false")
            boolean visibleToPatient,

            @RequestParam("file") MultipartFile file,

            Authentication authentication
    ) {

        Long documentId = documentService.uploadDocument(
                authentication.getName(),
                hospitalId,
                patientId,
                hospitalStayId,
                title,
                documentType,
                visibleToPatient,
                file
        );

        return new CreateDocumentResponse(documentId);
    }

    // Pobranie dokumentacji pacjenta przez lekarza
    @GetMapping(
            "/api/hospitals/{hospitalId}/patients/{patientId}/documents"
    )
    public List<MedicalDocumentService.DocumentView>
    getPatientDocuments(
            @PathVariable @Positive Long hospitalId,
            @PathVariable @Positive Long patientId,
            @RequestParam @Positive Long hospitalStayId,
            Authentication authentication
    ) {

        return documentService.getPatientDocuments(
                authentication.getName(),
                hospitalId,
                patientId,
                hospitalStayId
        );
    }

    // Pobranie własnych udostępnionych dokumentów pacjenta
    @GetMapping("/api/patient/me/documents")
    public List<MedicalDocumentService.DocumentView>
    getMyDocuments(
            Authentication authentication
    ) {

        return documentService.getMyDocuments(
                authentication.getName()
        );
    }

    // Pobranie pliku dokumentu przez pacjenta
    @GetMapping(
            "/api/patient/me/documents/{documentId}/download"
    )
    public ResponseEntity<byte[]> downloadMyDocument(
            @PathVariable @Positive Long documentId,
            Authentication authentication
    ) {

        MedicalDocumentService.DocumentDownload document =
                documentService.downloadMyDocument(
                        authentication.getName(),
                        documentId
                );

        // Przygotowanie nazwy pobieranego pliku
        ContentDisposition disposition =
                ContentDisposition.attachment()
                        .filename(
                                document.filename(),
                                StandardCharsets.UTF_8
                        )
                        .build();

        // Zwrócenie zawartości dokumentu do przeglądarki
        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                document.contentType()
                        )
                )
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposition.toString()
                )
                .header(
                        "X-Content-Type-Options",
                        "nosniff"
                )
                .cacheControl(CacheControl.noStore())
                .body(document.content());
    }

    // Wycofanie dokumentu przez uprawnionego lekarza
    @PostMapping(
            "/api/hospitals/{hospitalId}/patients/{patientId}/documents/{documentId}/withdraw"
    )
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdrawDocument(
            @PathVariable @Positive Long hospitalId,
            @PathVariable @Positive Long patientId,
            @PathVariable @Positive Long documentId,
            @RequestBody WithdrawDocumentRequest request,
            Authentication authentication
    ) {

        documentService.withdrawDocument(
                authentication.getName(),
                hospitalId,
                patientId,
                documentId,
                request.reason()
        );
    }
}