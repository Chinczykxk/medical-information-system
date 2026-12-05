
package com.medicalsystem.hospital;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HospitalServiceTest {

    private HospitalRepository hospitalRepository;
    private HospitalService hospitalService;

    @BeforeEach
    void setUp() {
        hospitalRepository = mock(HospitalRepository.class);
        hospitalService = new HospitalService(hospitalRepository);
    }


    @Test
    void shouldCreateHospital() {

        HospitalRequest request = new HospitalRequest(
                "Szpital Wojewódzki",
                "ul. Zdrowia 15"
        );

        Hospital savedHospital = new Hospital(
                "Szpital Wojewódzki",
                "ul. Zdrowia 15"
        );

        when(hospitalRepository.save(any(Hospital.class)))
                .thenReturn(savedHospital);

        HospitalResponse result = hospitalService.createHospital(request);

        ArgumentCaptor<Hospital> captor =
                ArgumentCaptor.forClass(Hospital.class);

        verify(hospitalRepository).save(captor.capture());

        Hospital hospitalToSave = captor.getValue();

        assertEquals("Szpital Wojewódzki", hospitalToSave.getName());
        assertEquals("ul. Zdrowia 15", hospitalToSave.getAddress());

        assertEquals("Szpital Wojewódzki", result.name());
        assertEquals("ul. Zdrowia 15", result.address());
    }



    @Test
    void shouldReturnEmptyListWhenNoHospitalsExist() {

        when(hospitalRepository.findAll())
                .thenReturn(List.of());

        List<HospitalResponse> result =
                hospitalService.getAllHospitals();

        assertTrue(result.isEmpty());
        verify(hospitalRepository).findAll();
    }

    @Test
    void shouldReturnHospitalResponse() {

        Hospital hospital = mock(Hospital.class);

        when(hospital.getId()).thenReturn(1L);
        when(hospital.getName()).thenReturn("Szpital Testowy");
        when(hospital.getAddress()).thenReturn("ul. Testowa 1");

        when(hospitalRepository.findAll())
                .thenReturn(List.of(hospital));

        List<HospitalResponse> result =
                hospitalService.getAllHospitals();

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).id());
        assertEquals("Szpital Testowy", result.get(0).name());
        assertEquals("ul. Testowa 1", result.get(0).address());

        verify(hospitalRepository).findAll();
    }
}
