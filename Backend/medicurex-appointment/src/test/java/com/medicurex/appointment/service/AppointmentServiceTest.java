package com.medicurex.appointment.service;

import com.medicurex.appointment.client.ApprovedDoctorDirectory;
import com.medicurex.appointment.client.ProfileDirectoryService;
import com.medicurex.appointment.dto.CreateAppointmentRequest;
import com.medicurex.appointment.exception.ApiException;
import com.medicurex.appointment.model.Appointment;
import com.medicurex.appointment.model.AppointmentStatus;
import com.medicurex.appointment.repository.AppointmentRepository;
import com.medicurex.appointment.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentServiceTest {

    @Mock private AppointmentRepository appointmentRepository;
    @Mock private ProfileDirectoryService profileDirectoryService;

    private AppointmentService service;
    private final AuthenticatedUser patient = new AuthenticatedUser(11L, "patient@example.test", "PATIENT");

    @BeforeEach
    void setUp() {
        service = new AppointmentService(appointmentRepository, profileDirectoryService,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void shouldCreatePendingAppointmentAndNormalizeOptionalText() {
        ApprovedDoctorDirectory doctor = doctor(22L);
        when(profileDirectoryService.requireApprovedDoctor(7L)).thenReturn(doctor);
        when(appointmentRepository.lockDoctorOverlaps(eq(22L), any(), any(), any(), anySet())).thenReturn(List.of());
        when(appointmentRepository.lockPatientOverlaps(eq(11L), any(), any(), any(), anySet())).thenReturn(List.of());
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(call -> call.getArgument(0));

        service.create(patient, request(LocalDate.of(2026, 1, 2), "  Morning  "));

        ArgumentCaptor<Appointment> captor = ArgumentCaptor.forClass(Appointment.class);
        verify(appointmentRepository).save(captor.capture());
        Appointment saved = captor.getValue();
        assertEquals(11L, saved.getPatientUserId());
        assertEquals(22L, saved.getDoctorUserId());
        assertEquals(AppointmentStatus.PENDING, saved.getStatus());
        assertEquals("Morning", saved.getSlotLabel());
        assertEquals("Checkup", saved.getReason());
        assertEquals("Bring records", saved.getNotes());
    }

    @Test
    void shouldRejectNonIncreasingTimeRangeBeforeCallingDependencies() {
        CreateAppointmentRequest request = request(LocalDate.of(2026, 1, 2), null);
        request.setEndTime(request.getStartTime());

        ApiException error = assertThrows(ApiException.class, () -> service.create(patient, request));

        assertEquals(400, error.getStatus().value());
        verify(profileDirectoryService, never()).requireApprovedDoctor(any());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void shouldRejectSlotNotAdvertisedByDoctor() {
        when(profileDirectoryService.requireApprovedDoctor(7L)).thenReturn(doctor(22L));

        ApiException error = assertThrows(ApiException.class,
                () -> service.create(patient, request(LocalDate.of(2026, 1, 2), "Evening")));

        assertEquals(400, error.getStatus().value());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void shouldReturnNotFoundWhenAppointmentDoesNotExist() {
        when(appointmentRepository.findById(99L)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> service.getById(patient, 99L));

        assertEquals(404, error.getStatus().value());
    }

    @Test
    void shouldConfirmThenCompleteAppointmentForAssignedDoctor() {
        Appointment appointment = appointment(AppointmentStatus.PENDING);
        when(appointmentRepository.findById(45L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(call -> call.getArgument(0));
        AuthenticatedUser doctor = new AuthenticatedUser(22L, "doctor@example.test", "DOCTOR");

        service.confirm(doctor, 45L);
        assertEquals(AppointmentStatus.CONFIRMED, appointment.getStatus());

        service.complete(doctor, 45L);

        assertEquals(AppointmentStatus.COMPLETED, appointment.getStatus());
        verify(appointmentRepository, org.mockito.Mockito.times(2)).save(appointment);
    }

    @Test
    void shouldRejectCompletionBeforeConfirmation() {
        when(appointmentRepository.findById(45L)).thenReturn(Optional.of(appointment(AppointmentStatus.PENDING)));

        ApiException error = assertThrows(ApiException.class,
                () -> service.complete(new AuthenticatedUser(22L, "doctor@example.test", "DOCTOR"), 45L));

        assertEquals(409, error.getStatus().value());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void shouldRejectDoctorOverlapBeforeCheckingPatientOverlap() {
        ApprovedDoctorDirectory doctor = doctor(22L);
        when(profileDirectoryService.requireApprovedDoctor(7L)).thenReturn(doctor);
        when(appointmentRepository.lockDoctorOverlaps(eq(22L), any(), any(), any(), anySet()))
                .thenReturn(List.of(new Appointment()));

        ApiException error = assertThrows(ApiException.class,
                () -> service.create(patient, request(LocalDate.of(2026, 1, 2), "Morning")));

        assertEquals(409, error.getStatus().value());
        verify(appointmentRepository, never()).lockPatientOverlaps(any(), any(), any(), any(), anySet());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void shouldRejectAvailabilityRequestWithoutDate() {
        ApiException error = assertThrows(ApiException.class, () -> service.availability(7L, null));

        assertEquals(400, error.getStatus().value());
        verify(profileDirectoryService, never()).requireApprovedDoctor(any());
    }

    @Test
    void shouldCancelOwnAppointmentAndNormalizeCancellationReason() {
        Appointment appointment = appointment(AppointmentStatus.CONFIRMED);
        when(appointmentRepository.findById(45L)).thenReturn(Optional.of(appointment));
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(call -> call.getArgument(0));

        service.cancel(patient, 45L, "  Schedule changed  ");

        assertEquals(AppointmentStatus.CANCELLED, appointment.getStatus());
        assertEquals("Schedule changed", appointment.getCancellationReason());
    }

    @Test
    void shouldForbidCancellationByAnotherPatient() {
        when(appointmentRepository.findById(45L)).thenReturn(Optional.of(appointment(AppointmentStatus.PENDING)));

        ApiException error = assertThrows(ApiException.class,
                () -> service.cancel(new AuthenticatedUser(99L, "other@example.test", "PATIENT"), 45L, "reason"));

        assertEquals(403, error.getStatus().value());
        verify(appointmentRepository, never()).save(any());
    }

    private ApprovedDoctorDirectory doctor(Long authUserId) {
        ApprovedDoctorDirectory doctor = new ApprovedDoctorDirectory();
        doctor.setId(7L);
        doctor.setAuthUserId(authUserId);
        doctor.setFullName("Dr Example");
        doctor.setSpecialization("General practice");
        doctor.setAvailabilitySlots(List.of("Morning"));
        return doctor;
    }

    private Appointment appointment(AppointmentStatus status) {
        Appointment appointment = new Appointment();
        appointment.setPatientUserId(11L);
        appointment.setDoctorUserId(22L);
        appointment.setStatus(status);
        return appointment;
    }

    private CreateAppointmentRequest request(LocalDate date, String slot) {
        CreateAppointmentRequest request = new CreateAppointmentRequest();
        request.setDoctorProfileId(7L);
        request.setAppointmentDate(date);
        request.setStartTime(LocalTime.of(9, 0));
        request.setEndTime(LocalTime.of(9, 30));
        request.setSlotLabel(slot);
        request.setReason(" Checkup ");
        request.setNotes(" Bring records ");
        return request;
    }
}
