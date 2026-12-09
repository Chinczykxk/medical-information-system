
package com.medicalsystem.staff;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface StaffWardRepository
        extends JpaRepository<StaffWard, StaffWardId> {

    List<StaffWard> findByStaffAssignmentId(Long staffAssignmentId);

    List<StaffWard> findByWardId(Long wardId);
}
