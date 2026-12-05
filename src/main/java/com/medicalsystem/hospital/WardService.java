
package com.medicalsystem.hospital;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class WardService {

    private final WardRepository wardRepository;
    private final HospitalRepository hospitalRepository;

    public WardService(WardRepository wardRepository,
                       HospitalRepository hospitalRepository) {
        this.wardRepository = wardRepository;
        this.hospitalRepository = hospitalRepository;
    }

    public List<WardResponse> getWards(Long hospitalId) {

        if (!hospitalRepository.existsById(hospitalId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Szpital nie istnieje"
            );
        }

        return wardRepository.findByHospitalId(hospitalId)
                .stream()
                .map(ward -> new WardResponse(
                        ward.getId(),
                        ward.getHospitalId(),
                        ward.getName()
                ))
                .toList();
    }

    public WardResponse createWard(Long hospitalId, WardRequest request) {

        if (!hospitalRepository.existsById(hospitalId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Szpital nie istnieje"
            );
        }

        String name = request.name().trim();

        if (wardRepository.existsByHospitalIdAndName(hospitalId, name)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Oddział o tej nazwie już istnieje"
            );
        }

        Ward ward = new Ward(hospitalId, name);
        Ward savedWard = wardRepository.save(ward);

        return new WardResponse(
                savedWard.getId(),
                savedWard.getHospitalId(),
                savedWard.getName()
        );
    }
}
