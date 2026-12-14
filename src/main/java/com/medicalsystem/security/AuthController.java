
package com.medicalsystem.security;

import com.medicalsystem.staff.RoleRepository;
import com.medicalsystem.staff.StaffAssignmentRepository;
import com.medicalsystem.user.User;
import com.medicalsystem.user.UserRepository;
import com.medicalsystem.hospital.HospitalRepository;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final StaffAssignmentRepository staffAssignmentRepository;
    private final RoleRepository roleRepository;
    private final HospitalRepository hospitalRepository;

    public AuthController(
            UserRepository userRepository,
            StaffAssignmentRepository staffAssignmentRepository,
            RoleRepository roleRepository,
            HospitalRepository hospitalRepository
    ) {
        this.userRepository = userRepository;
        this.staffAssignmentRepository = staffAssignmentRepository;
        this.roleRepository = roleRepository;
        this.hospitalRepository = hospitalRepository;
    }

    @GetMapping("/me")
    public MeResponse currentUser(Authentication authentication) {

        User user = userRepository
                .findByUsername(authentication.getName())
                .orElseThrow();

        List<HospitalAccess> hospitals = staffAssignmentRepository
                .findByUserIdAndActiveTrue(user.getId())
                .stream()
                .map(assignment -> {

                    String role = roleRepository
                            .findById(assignment.getRoleId())
                            .orElseThrow()
                            .getCode();

                    String hospitalName = hospitalRepository
                            .findById(assignment.getHospitalId())
                            .orElseThrow()
                            .getName();

                    return new HospitalAccess(
                            assignment.getHospitalId(),
                            hospitalName,
                            role
                    );
                })
                .toList();

        return new MeResponse(
                user.getId(),
                user.getUsername(),
                hospitals
        );
    }

    public record HospitalAccess(
            Long hospitalId,
            String hospitalName,
            String role
    ) {
    }

    public record MeResponse(
            Long id,
            String username,
            List<HospitalAccess> hospitals
    ) {
    }
}
