package com.medicalsystem.patient;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/patients")
public class PatientController {

    private final PatientService patientService;

    // Wstrzyknięcie serwisu obsługującego pacjentów
    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    // Utworzenie pacjenta przez administratora
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatePatientResponse createPatient(
            @PathVariable Long hospitalId,
            @Valid @RequestBody CreatePatientRequest request,
            Authentication authentication
    ) {

        Long patientId = patientService.createPatient(
                authentication.getName(),
                hospitalId,
                request.firstName(),
                request.lastName(),
                request.dateOfBirth()
        );

        return new CreatePatientResponse(patientId);
    }

    // Pobranie listy dostępnych pacjentów
    @GetMapping
    public List<PatientService.PatientView> getPatients(
            @PathVariable Long hospitalId,
            Authentication authentication
    ) {

        return patientService.getPatients(
                authentication.getName(),
                hospitalId
        );
    }

    // Pobranie szczegółów konkretnego pacjenta
    @GetMapping("/{patientId}")
    public PatientService.PatientView getPatient(
            @PathVariable Long hospitalId,
            @PathVariable @Positive Long patientId,
            Authentication authentication
    ) {

        return patientService.getPatient(
                authentication.getName(),
                hospitalId,
                patientId
        );
    }

    // Odpowiedź po utworzeniu pacjenta
    public record CreatePatientResponse(Long patientId) {}
}