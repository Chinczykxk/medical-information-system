
package com.medicalsystem.staff;

import com.medicalsystem.hospital.HospitalRepository;
import com.medicalsystem.hospital.Ward;
import com.medicalsystem.hospital.WardRepository;
import com.medicalsystem.user.User;
import com.medicalsystem.user.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StaffService {

    private final StaffAssignmentRepository assignmentRepository;
    private final StaffWardRepository staffWardRepository;
    private final UserRepository userRepository;
    private final HospitalRepository hospitalRepository;
    private final RoleRepository roleRepository;
    private final WardRepository wardRepository;

    public StaffService(
            StaffAssignmentRepository assignmentRepository,
            StaffWardRepository staffWardRepository,
            UserRepository userRepository,
            HospitalRepository hospitalRepository,
            RoleRepository roleRepository,
            WardRepository wardRepository
    ) {
        this.assignmentRepository = assignmentRepository;
        this.staffWardRepository = staffWardRepository;
        this.userRepository = userRepository;
        this.hospitalRepository = hospitalRepository;
        this.roleRepository = roleRepository;
        this.wardRepository = wardRepository;
    }

    @Transactional
    public Long assignToHospital(
            Long userId,
            Long hospitalId,
            String roleCode
    ) {

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Użytkownik nie istnieje"
                ));

        if (!user.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Konto użytkownika jest nieaktywne"
            );
        }

        if (!hospitalRepository.existsById(hospitalId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Szpital nie istnieje"
            );
        }

        Role role = roleRepository.findByCode(roleCode)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Rola nie istnieje"
                ));

        if (assignmentRepository.existsByUserIdAndHospitalId(
                userId, hospitalId)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Użytkownik jest już przypisany do tego szpitala"
            );
        }

        StaffAssignment assignment = new StaffAssignment(
                userId,
                hospitalId,
                role.getId()
        );

        return assignmentRepository.save(assignment).getId();
    }

    @Transactional
    public void assignToWard(
            Long staffAssignmentId,
            Long wardId
    ) {

        StaffAssignment assignment = assignmentRepository
                .findById(staffAssignmentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Przypisanie pracownika nie istnieje"
                ));

        if (!assignment.isActive()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Przypisanie pracownika jest nieaktywne"
            );
        }

        Ward ward = wardRepository.findById(wardId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Oddział nie istnieje"
                ));

        if (!assignment.getHospitalId().equals(ward.getHospitalId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Pracownik i oddział należą do różnych szpitali"
            );
        }

        StaffWardId id = new StaffWardId(
                staffAssignmentId,
                wardId
        );

        if (staffWardRepository.existsById(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Pracownik jest już przypisany do tego oddziału"
            );
        }

        StaffWard staffWard = new StaffWard(
                staffAssignmentId,
                wardId,
                assignment.getHospitalId()
        );

        staffWardRepository.save(staffWard);
    }
}
