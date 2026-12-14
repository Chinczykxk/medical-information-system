
package com.medicalsystem.staff;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface StaffAssignmentRepository
        extends JpaRepository<StaffAssignment, Long> {

    List<StaffAssignment> findByUserId(Long userId);

    List<StaffAssignment> findByHospitalId(Long hospitalId);

    List<StaffAssignment> findByUserIdAndActiveTrue(Long userId);

    Optional<StaffAssignment> findByUserIdAndHospitalId(
            Long userId,
            Long hospitalId
    );

    boolean existsByUserIdAndHospitalId(
            Long userId,
            Long hospitalId
    );
}
