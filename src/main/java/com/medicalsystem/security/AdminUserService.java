
package com.medicalsystem.security;

import com.medicalsystem.staff.StaffService;
import com.medicalsystem.user.UserService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Set;

@Service
public class AdminUserService {

    private static final Set<String> ALLOWED_ROLES =
            Set.of("DOCTOR", "NURSE");

    private final HospitalAccessService hospitalAccessService;
    private final UserService userService;
    private final StaffService staffService;

    public AdminUserService(
            HospitalAccessService hospitalAccessService,
            UserService userService,
            StaffService staffService
    ) {
        this.hospitalAccessService = hospitalAccessService;
        this.userService = userService;
        this.staffService = staffService;
    }

    @Transactional
    public Long createStaff(
            String adminUsername,
            Long hospitalId,
            String username,
            String password,
            String firstName,
            String lastName,
            String roleCode
    ) {

        // Administrator musi należeć do wskazanego szpitala
        if (!hospitalAccessService.isHospitalAdmin(
                adminUsername, hospitalId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do tego szpitala"
            );
        }

        // Administrator nie może sobie tworzyć kolejnych adminów
        if (!ALLOWED_ROLES.contains(roleCode)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Niedozwolona rola pracownika"
            );
        }

        // Konto z hasłem zahashowanym przez BCrypt
        Long userId = userService.createUser(
                username, password, firstName, lastName
        );

        // Przypisanie nowego użytkownika do szpitala i roli
        staffService.assignToHospital(
                userId, hospitalId, roleCode
        );

        return userId;
    }
}
