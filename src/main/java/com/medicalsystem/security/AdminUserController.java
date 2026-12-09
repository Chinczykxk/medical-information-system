
package com.medicalsystem.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/hospitals/{hospitalId}/staff")
public class AdminUserController {

    private final AdminUserService adminUserService;

    public AdminUserController(AdminUserService adminUserService) {
        this.adminUserService = adminUserService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreateStaffResponse createStaff(
            @PathVariable Long hospitalId,
            @Valid @RequestBody CreateStaffRequest request,
            Authentication authentication
    ) {

        Long userId = adminUserService.createStaff(
                authentication.getName(),
                hospitalId,
                request.username(),
                request.password(),
                request.firstName(),
                request.lastName(),
                request.roleCode()
        );

        return new CreateStaffResponse(userId);
    }

    public record CreateStaffRequest(
            @NotBlank String username,
            @NotBlank String password,
            @NotBlank String firstName,
            @NotBlank String lastName,
            @NotBlank String roleCode
    ) {}

    public record CreateStaffResponse(Long userId) {}
}
