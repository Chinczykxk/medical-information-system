package com.medicalsystem.hospital;

import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class HospitalService {

    private final HospitalRepository hospitalRepository;

    public HospitalService(HospitalRepository hospitalRepository) {
        this.hospitalRepository = hospitalRepository;
    }

    public List<HospitalResponse> getAllHospitals() {
        return hospitalRepository.findAll()
                .stream()
                .map(hospital -> new HospitalResponse(
                        hospital.getId(),
                        hospital.getName(),
                        hospital.getAddress()
                ))
                .toList();
    }

    public HospitalResponse createHospital(HospitalRequest request) {

        Hospital hospital = new Hospital(
                request.name(),
                request.address()
        );

        Hospital savedHospital = hospitalRepository.save(hospital);

        return new HospitalResponse(
                savedHospital.getId(),
                savedHospital.getName(),
                savedHospital.getAddress()
        );
    }
}

