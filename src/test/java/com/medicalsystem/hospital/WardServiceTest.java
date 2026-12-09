
package com.medicalsystem.hospital;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WardServiceTest {

    private WardRepository wardRepository;
    private HospitalRepository hospitalRepository;
    private WardService wardService;

    @BeforeEach
    void setUp() {
        wardRepository = mock(WardRepository.class);
        hospitalRepository = mock(HospitalRepository.class);

        wardService = new WardService(
                wardRepository,
                hospitalRepository
        );
    }

    @Test
    void shouldReturnWardsForHospital() {
        when(hospitalRepository.existsById(4L)).thenReturn(true);
        when(wardRepository.findByHospitalId(4L))
                .thenReturn(List.of(new Ward(4L, "Kardiologia")));

        List<WardResponse> result = wardService.getWards(4L);

        assertEquals(1, result.size());
        assertEquals(4L, result.get(0).hospitalId());
        assertEquals("Kardiologia", result.get(0).name());

        verify(wardRepository).findByHospitalId(4L);
    }

    @Test
    void shouldCreateWard() {
        when(hospitalRepository.existsById(4L)).thenReturn(true);

        when(wardRepository.save(any(Ward.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        WardResponse result = wardService.createWard(
                4L,
                new WardRequest("Kardiologia")
        );

        assertEquals(4L, result.hospitalId());
        assertEquals("Kardiologia", result.name());

        verify(wardRepository).save(any(Ward.class));
    }

    @Test
    void shouldRejectWardForNonExistingHospital() {
        when(hospitalRepository.existsById(999L)).thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> wardService.createWard(
                        999L,
                        new WardRequest("Kardiologia")
                )
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(wardRepository, never()).save(any(Ward.class));
    }

    @Test
    void shouldRejectDuplicateWard() {
        when(hospitalRepository.existsById(4L)).thenReturn(true);

        when(wardRepository.existsByHospitalIdAndName(
                4L, "Kardiologia"
        )).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> wardService.createWard(
                        4L,
                        new WardRequest("Kardiologia")
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(wardRepository, never()).save(any(Ward.class));
    }
}
