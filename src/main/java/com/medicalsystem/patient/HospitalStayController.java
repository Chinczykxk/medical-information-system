
package com.medicalsystem.patient;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/stays")
public class HospitalStayController {

    private final HospitalStayService stayService;

    public HospitalStayController(HospitalStayService stayService) {
        this.stayService = stayService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateStayResponse admit(
            @PathVariable Long hospitalId,
            @Valid @RequestBody CreateStayRequest request,
            Authentication authentication
    ) {

        Long stayId = stayService.admitPatient(
                authentication.getName(),
                hospitalId,
                request.patientId(),
                request.wardId()
        );

        return new CreateStayResponse(stayId);
    }

    public record CreateStayRequest(
            @NotNull @Positive Long patientId,
            @NotNull @Positive Long wardId
    ) {}

    public record CreateStayResponse(Long stayId) {}
}
