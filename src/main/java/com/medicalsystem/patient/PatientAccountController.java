package com.medicalsystem.patient;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class PatientAccountController {

    private final PatientAccountService patientAccountService;

    public PatientAccountController(
            PatientAccountService patientAccountService
    ) {
        this.patientAccountService = patientAccountService;
    }

    // Utworzenie konta istniejącego pacjenta
    @PostMapping("/api/hospitals/{hospitalId}/patients/{patientId}/account")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateAccountResponse createAccount(
            @PathVariable @Positive Long hospitalId,
            @PathVariable @Positive Long patientId,
            @Valid @RequestBody CreateAccountRequest request,
            Authentication authentication
    ) {

        Long userId = patientAccountService.createPatientAccount(
                authentication.getName(),
                hospitalId,
                patientId,
                request.username(),
                request.password()
        );

        return new CreateAccountResponse(userId);
    }

    // Pobranie profilu pacjenta
    @GetMapping("/api/patient/me")
    public PatientAccountService.PatientProfile getMyProfile(
            Authentication authentication
    ) {

        return patientAccountService.getMyProfile(
                authentication.getName()
        );
    }

    // Pobranie  hospitalizacji
    @GetMapping("/api/patient/me/stays")
    public List<PatientAccountService.PatientStay> getMyStays(
            Authentication authentication
    ) {

        return patientAccountService.getMyStays(
                authentication.getName()
        );
    }


    public record CreateAccountRequest(
            @NotBlank
            @Size(min = 3, max = 30)
            String username,

            @NotBlank
            @Size(min = 12)
            String password
    ) {}


    public record CreateAccountResponse(Long userId) {}
}