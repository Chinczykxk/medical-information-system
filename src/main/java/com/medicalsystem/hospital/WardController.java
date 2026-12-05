
package com.medicalsystem.hospital;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/wards")
public class WardController {

    private final WardService wardService;

    public WardController(WardService wardService) {
        this.wardService = wardService;
    }

    @GetMapping
    public List<WardResponse> getWards(
            @PathVariable Long hospitalId) {

        return wardService.getWards(hospitalId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public WardResponse createWard(
            @PathVariable Long hospitalId,
            @Valid @RequestBody WardRequest request) {

        return wardService.createWard(hospitalId, request);
    }
}
