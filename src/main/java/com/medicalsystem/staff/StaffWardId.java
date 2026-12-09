
package com.medicalsystem.staff;

import java.io.Serializable;
import java.util.Objects;

public class StaffWardId implements Serializable {

    private Long staffAssignmentId;
    private Long wardId;

    public StaffWardId() {
    }

    public StaffWardId(Long staffAssignmentId, Long wardId) {
        this.staffAssignmentId = staffAssignmentId;
        this.wardId = wardId;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof StaffWardId other)) return false;

        return Objects.equals(staffAssignmentId, other.staffAssignmentId)
                && Objects.equals(wardId, other.wardId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(staffAssignmentId, wardId);
    }
}
