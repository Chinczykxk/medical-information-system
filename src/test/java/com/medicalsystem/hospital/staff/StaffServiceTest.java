
package com.medicalsystem.hospital.staff;

import com.medicalsystem.hospital.HospitalRepository;
import com.medicalsystem.hospital.Ward;
import com.medicalsystem.hospital.WardRepository;
import com.medicalsystem.staff.*;
import com.medicalsystem.user.User;
import com.medicalsystem.user.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class StaffServiceTest {

    private StaffAssignmentRepository assignmentRepository;
    private StaffWardRepository staffWardRepository;
    private UserRepository userRepository;
    private HospitalRepository hospitalRepository;
    private RoleRepository roleRepository;
    private WardRepository wardRepository;

    private StaffService staffService;

    @BeforeEach
    void setUp() {
        assignmentRepository = mock(StaffAssignmentRepository.class);
        staffWardRepository = mock(StaffWardRepository.class);
        userRepository = mock(UserRepository.class);
        hospitalRepository = mock(HospitalRepository.class);
        roleRepository = mock(RoleRepository.class);
        wardRepository = mock(WardRepository.class);

        staffService = new StaffService(
                assignmentRepository,
                staffWardRepository,
                userRepository,
                hospitalRepository,
                roleRepository,
                wardRepository
        );
    }

    @Test
    void shouldRejectNonExistingHospital() {
        User user = new User(
                "lekarz@test.pl", "hash", "Jan", "Kowalski"
        );

        when(userRepository.findById(7L))
                .thenReturn(java.util.Optional.of(user));

        when(hospitalRepository.existsById(999L))
                .thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> staffService.assignToHospital(7L, 999L, "DOCTOR")
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void shouldRejectDuplicateHospitalAssignment() {
        User user = new User(
                "lekarz@test.pl", "hash", "Jan", "Kowalski"
        );

        Role role = mock(Role.class);
        when(role.getId()).thenReturn(1L);

        when(userRepository.findById(7L))
                .thenReturn(java.util.Optional.of(user));
        when(hospitalRepository.existsById(4L)).thenReturn(true);
        when(roleRepository.findByCode("DOCTOR"))
                .thenReturn(java.util.Optional.of(role));

        when(assignmentRepository.existsByUserIdAndHospitalId(7L, 4L))
                .thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> staffService.assignToHospital(7L, 4L, "DOCTOR")
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(assignmentRepository, never()).save(any());
    }

    @Test
    void shouldRejectInactiveAssignment() {
        StaffAssignment assignment = mock(StaffAssignment.class);

        when(assignmentRepository.findById(10L))
                .thenReturn(java.util.Optional.of(assignment));
        when(assignment.isActive()).thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> staffService.assignToWard(10L, 1L)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(staffWardRepository, never()).save(any());
    }

    @Test
    void shouldRejectWardFromDifferentHospital() {
        StaffAssignment assignment = new StaffAssignment(7L, 4L, 1L);
        Ward ward = new Ward(5L, "Neurologia");

        when(assignmentRepository.findById(10L))
                .thenReturn(java.util.Optional.of(assignment));

        when(wardRepository.findById(2L))
                .thenReturn(java.util.Optional.of(ward));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> staffService.assignToWard(10L, 2L)
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(staffWardRepository, never()).save(any());
    }
    @Test
    void shouldAssignStaffToWard() {
        StaffAssignment assignment = new StaffAssignment(7L, 4L, 1L);
        Ward ward = new Ward(4L, "Kardiologia");

        when(assignmentRepository.findById(10L))
                .thenReturn(java.util.Optional.of(assignment));

        when(wardRepository.findById(1L))
                .thenReturn(java.util.Optional.of(ward));

        staffService.assignToWard(10L, 1L);

        org.mockito.ArgumentCaptor<StaffWard> captor =
                org.mockito.ArgumentCaptor.forClass(StaffWard.class);

        verify(staffWardRepository).save(captor.capture());

        StaffWard saved = captor.getValue();

        assertEquals(10L, saved.getStaffAssignmentId());
        assertEquals(1L, saved.getWardId());
        assertEquals(4L, saved.getHospitalId());
    }


    @Test
    void shouldAssignStaffToHospital() {
        // ARRANGE — przygotowanie danych
        User user = mock(User.class);
        Role role = mock(Role.class);
        StaffAssignment savedAssignment = mock(StaffAssignment.class);

        when(user.isActive()).thenReturn(true);
        when(userRepository.findById(7L))
                .thenReturn(Optional.of(user));

        when(hospitalRepository.existsById(4L))
                .thenReturn(true);

        when(roleRepository.findByCode("DOCTOR"))
                .thenReturn(Optional.of(role));
        when(role.getId()).thenReturn(1L);

        when(assignmentRepository.existsByUserIdAndHospitalId(7L, 4L))
                .thenReturn(false);

        when(assignmentRepository.save(any(StaffAssignment.class)))
                .thenReturn(savedAssignment);
        when(savedAssignment.getId()).thenReturn(10L);

        // ACT — wywołanie prawdziwej metody
        Long result = staffService.assignToHospital(7L, 4L, "DOCTOR");

        // ASSERT — sprawdzenie wyniku
        assertEquals(10L, result);

        ArgumentCaptor<StaffAssignment> captor =
                ArgumentCaptor.forClass(StaffAssignment.class);

        verify(assignmentRepository).save(captor.capture());

        StaffAssignment assignment = captor.getValue();

        assertEquals(7L, assignment.getUserId());
        assertEquals(4L, assignment.getHospitalId());
        assertEquals(1L, assignment.getRoleId());
        assertTrue(assignment.isActive());
    }

}
