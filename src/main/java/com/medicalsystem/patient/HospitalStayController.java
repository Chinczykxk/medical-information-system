package com.medicalsystem.patient;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/stays")
public class HospitalStayController {

    private final HospitalStayService stayService;

    // Wstrzyknięcie serwisu hospitalizacji
    public HospitalStayController(HospitalStayService stayService) {
        this.stayService = stayService;
    }

    // Przyjęcie pacjenta do szpitala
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

    // Pobranie historii pobytów pacjenta
    @GetMapping
    public List<HospitalStayService.StayView> getPatientStays(
            @PathVariable Long hospitalId,
            @RequestParam @Positive Long patientId,
            Authentication authentication
    ) {

        return stayService.getPatientStays(
                authentication.getName(),
                hospitalId,
                patientId
        );
    }

    // Pobranie szczegółów hospitalizacji
    @GetMapping("/{stayId}")
    public HospitalStayService.StayView getStay(
            @PathVariable Long hospitalId,
            @PathVariable @Positive Long stayId,
            Authentication authentication
    ) {

        return stayService.getStay(
                authentication.getName(),
                hospitalId,
                stayId
        );
    }

    // Pobranie historii lokalizacji
    @GetMapping("/{stayId}/locations")
    public List<HospitalStayService.LocationHistoryView> getLocations(
            @PathVariable Long hospitalId,
            @PathVariable @Positive Long stayId,
            Authentication authentication
    ) {

        return stayService.getLocationHistory(
                authentication.getName(),
                hospitalId,
                stayId
        );
    }

    // Dane wymagane przy przyjęciu pacjenta
    public record CreateStayRequest(
            @NotNull @Positive Long patientId,
            @NotNull @Positive Long wardId
    ) {}

    // Odpowiedź po utworzeniu hospitalizacji
    public record CreateStayResponse(Long stayId) {}
}