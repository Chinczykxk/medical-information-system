
package com.medicalsystem.patient;

import com.medicalsystem.hospital.Ward;
import com.medicalsystem.hospital.WardRepository;
import com.medicalsystem.security.HospitalAccessService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class HospitalStayService {

    private final HospitalStayRepository stayRepository;
    private final PatientRepository patientRepository;
    private final WardRepository wardRepository;
    private final HospitalAccessService hospitalAccessService;
    private final JdbcTemplate jdbcTemplate;

    public HospitalStayService(
            HospitalStayRepository stayRepository,
            PatientRepository patientRepository,
            WardRepository wardRepository,
            HospitalAccessService hospitalAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.stayRepository = stayRepository;
        this.patientRepository = patientRepository;
        this.wardRepository = wardRepository;
        this.hospitalAccessService = hospitalAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Long admitPatient(
            String adminUsername,
            Long hospitalId,
            Long patientId,
            Long wardId
    ) {

        // 1. Kontrola uprawnień administratora
        if (!hospitalAccessService.isHospitalAdmin(
                adminUsername, hospitalId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do szpitala"
            );
        }

        // 2. Czy pacjent istnieje?
        if (!patientRepository.existsById(patientId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Pacjent nie istnieje"
            );
        }

        // 3. Czy oddział istnieje?
        Ward ward = wardRepository.findById(wardId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Oddział nie istnieje"
                ));

        // 4. Czy oddział należy do wskazanego szpitala?
        if (!hospitalId.equals(ward.getHospitalId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Oddział należy do innego szpitala"
            );
        }

        // 5. Tworzymy hospitalizację
        HospitalStay stay = new HospitalStay(
                patientId, hospitalId, wardId
        );

        Long stayId = stayRepository.saveAndFlush(stay).getId();

        // 6. Pobieramy ID administratora z jego loginu
        Long adminId = jdbcTemplate.queryForObject(
                "SELECT id FROM users WHERE username = ?",
                Long.class,
                adminUsername
        );

        // 7. Zapisujemy pierwszą lokalizację pacjenta
        jdbcTemplate.update(
                """
                INSERT INTO patient_location_history
                (hospital_stay_id, hospital_id,
                 location_ward_id, status, changed_by)
                VALUES (?, ?, ?, ?, ?)
                """,
                stayId,
                hospitalId,
                wardId,
                "ON_WARD",
                adminId
        );

        return stayId;
    }
}
