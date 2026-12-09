
package com.medicalsystem.patient;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/patients")
public class PatientController {

    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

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

    public record CreatePatientResponse(Long patientId) {
    }
}
