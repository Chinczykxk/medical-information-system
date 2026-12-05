
package com.medicalsystem.hospital;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WardRepository extends JpaRepository<Ward, Long> {

    List<Ward> findByHospitalId(Long hospitalId);

    boolean existsByHospitalIdAndName(Long hospitalId, String name);
}
