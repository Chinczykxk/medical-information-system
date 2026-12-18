
package com.medicalsystem.recommendation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(
            RecommendationService recommendationService
    ) {
        this.recommendationService = recommendationService;
    }

    // Dane potrzebne do utworzenia zalecenia
    public record CreateRecommendationRequest(
            @NotBlank
            @Size(max = 200)
            String title,

            @NotBlank
            @Size(max = 5000)
            String content,

            @NotNull
            @Positive
            Long hospitalStayId
    ) {}

    // Odpowiedź po zapisaniu zalecenia
    public record CreateRecommendationResponse(
            Long recommendationId
    ) {}

    // Dodawanie zalecenia przez lekarza lub ordynatora
    @PostMapping(
            "/api/hospitals/{hospitalId}/patients/{patientId}/recommendations"
    )
    @ResponseStatus(HttpStatus.CREATED)
    public CreateRecommendationResponse createRecommendation(
            @PathVariable @Positive Long hospitalId,
            @PathVariable @Positive Long patientId,
            @Valid @RequestBody CreateRecommendationRequest request,
            Authentication authentication
    ) {

        Long recommendationId =
                recommendationService.createRecommendation(
                        authentication.getName(),
                        hospitalId,
                        patientId,
                        request.hospitalStayId(),
                        request.title(),
                        request.content()
                );

        return new CreateRecommendationResponse(recommendationId);
    }

    // Pobranie zaleceń hospitalizacji przez lekarza
    @GetMapping(
            "/api/hospitals/{hospitalId}/patients/{patientId}/recommendations"
    )
    public List<RecommendationService.RecommendationView>
    getHospitalStayRecommendations(
            @PathVariable @Positive Long hospitalId,
            @PathVariable @Positive Long patientId,
            @RequestParam @Positive Long hospitalStayId,
            Authentication authentication
    ) {

        return recommendationService.getHospitalStayRecommendations(
                authentication.getName(),
                hospitalId,
                patientId,
                hospitalStayId
        );
    }

    // Pobranie własnych zaleceń przez pacjenta
    @GetMapping("/api/patient/me/recommendations")
    public List<RecommendationService.RecommendationView>
    getMyRecommendations(
            Authentication authentication
    ) {

        return recommendationService.getMyRecommendations(
                authentication.getName()
        );
    }
}
