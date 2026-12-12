
package com.medicalsystem.security;

import com.medicalsystem.staff.StaffService;
import com.medicalsystem.user.UserService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BootstrapAdminService {

    private final JdbcTemplate jdbc;
    private final UserService userService;
    private final StaffService staffService;

    public BootstrapAdminService(
            JdbcTemplate jdbc,
            UserService userService,
            StaffService staffService
    ) {
        this.jdbc = jdbc;
        this.userService = userService;
        this.staffService = staffService;
    }

    @Transactional
    public void createInitialAdmin(
            Long hospitalId,
            String username,
            String password
    ) {
        Boolean adminExists = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM staff_assignments sa
                    JOIN roles r ON r.id = sa.role_id
                    WHERE r.code = 'ADMIN'
                      AND sa.active = TRUE
                )
                """,
                Boolean.class
        );

        if (Boolean.TRUE.equals(adminExists)) {
            throw new IllegalStateException(
                    "Aktywny administrator już istnieje"
            );
        }

        Boolean hospitalExists = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM hospitals
                    WHERE id = ?
                )
                """,
                Boolean.class,
                hospitalId
        );

        if (!Boolean.TRUE.equals(hospitalExists)) {
            throw new IllegalStateException(
                    "Szpital nie istnieje"
            );
        }

        Long userId = userService.createUser(
                username,
                password,
                "Administrator",
                "Systemu"
        );

        staffService.assignToHospital(
                userId,
                hospitalId,
                "ADMIN"
        );
    }
}
