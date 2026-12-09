
package com.medicalsystem.patient;

import com.medicalsystem.security.HospitalAccessService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

@Service
public class PatientService {

    private final PatientRepository patientRepository;
    private final HospitalAccessService hospitalAccessService;

    public PatientService(
            PatientRepository patientRepository,
            HospitalAccessService hospitalAccessService
    ) {
        this.patientRepository = patientRepository;
        this.hospitalAccessService = hospitalAccessService;
    }

    @Transactional
    public Long createPatient(
            String adminUsername,
            Long hospitalId,
            String firstName,
            String lastName,
            LocalDate dateOfBirth
    ) {
        if (!hospitalAccessService.isHospitalAdmin(
                adminUsername, hospitalId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do szpitala"
            );
        }

        Patient patient = new Patient(
                firstName.trim(),
                lastName.trim(),
                dateOfBirth
        );

        return patientRepository.save(patient).getId();
    }
}
