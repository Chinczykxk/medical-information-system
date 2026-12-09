
package com.medicalsystem.staff;

import jakarta.persistence.*;

@Entity
@Table(name = "staff_assignments")
public class StaffAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    @Column(name = "role_id", nullable = false)
    private Long roleId;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    protected StaffAssignment() {
    }

    public StaffAssignment(Long userId, Long hospitalId, Long roleId) {
        this.userId = userId;
        this.hospitalId = hospitalId;
        this.roleId = roleId;
        this.active = true;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public Long getRoleId() {
        return roleId;
    }

    public boolean isActive() {
        return active;
    }
}
