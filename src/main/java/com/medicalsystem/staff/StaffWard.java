
package com.medicalsystem.staff;

import jakarta.persistence.*;

@Entity
@Table(name = "staff_wards")
@IdClass(StaffWardId.class)
public class StaffWard {

    @Id
    @Column(name = "staff_assignment_id", nullable = false)
    private Long staffAssignmentId;

    @Id
    @Column(name = "ward_id", nullable = false)
    private Long wardId;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    protected StaffWard() {
    }

    public StaffWard(Long staffAssignmentId, Long wardId, Long hospitalId) {
        this.staffAssignmentId = staffAssignmentId;
        this.wardId = wardId;
        this.hospitalId = hospitalId;
    }

    public Long getStaffAssignmentId() {
        return staffAssignmentId;
    }

    public Long getWardId() {
        return wardId;
    }

    public Long getHospitalId() {
        return hospitalId;
    }
}
