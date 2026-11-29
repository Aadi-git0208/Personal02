package com.medicurex.prescription.service;

import com.medicurex.prescription.client.AppointmentLookupService;
import com.medicurex.prescription.client.AppointmentSnapshot;
import com.medicurex.prescription.dto.CreatePrescriptionRequest;
import com.medicurex.prescription.dto.CancelPrescriptionRequest;
import com.medicurex.prescription.dto.PrescriptionItemRequest;
import com.medicurex.prescription.exception.ApiException;
import com.medicurex.prescription.model.Prescription;
import com.medicurex.prescription.model.PrescriptionStatus;
import com.medicurex.prescription.repository.PrescriptionRepository;
import com.medicurex.prescription.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PrescriptionServiceTest {

    @Mock private PrescriptionRepository prescriptionRepository;
    @Mock private AppointmentLookupService appointmentLookupService;

    private PrescriptionService service;
    private final AuthenticatedUser doctor = new AuthenticatedUser(22L, "doctor@example.test", "DOCTOR");

    @BeforeEach
    void setUp() {
        service = new PrescriptionService(prescriptionRepository, appointmentLookupService);
    }

    @Test
    void shouldCreateActivePrescriptionForEligibleAppointment() {
        AppointmentSnapshot appointment = new AppointmentSnapshot();
        appointment.setId(9L);
        appointment.setPatientUserId(11L);
        appointment.setDoctorUserId(22L);
        appointment.setStatus("COMPLETED");
        when(appointmentLookupService.requireEligibleAppointment(9L, 22L)).thenReturn(appointment);
        when(prescriptionRepository.lockActiveByAppointmentId(9L, PrescriptionStatus.ACTIVE)).thenReturn(Optional.empty());
        when(prescriptionRepository.save(any(Prescription.class))).thenAnswer(call -> call.getArgument(0));

        service.create(doctor, request());

        ArgumentCaptor<Prescription> captor = ArgumentCaptor.forClass(Prescription.class);
        verify(prescriptionRepository).save(captor.capture());
        Prescription saved = captor.getValue();
        assertEquals(11L, saved.getPatientUserId());
        assertEquals(22L, saved.getDoctorUserId());
        assertEquals(9L, saved.getAppointmentId());
        assertEquals("Diagnosis", saved.getDiagnosis());
        assertEquals(PrescriptionStatus.ACTIVE, saved.getStatus());
        assertEquals(1, saved.getItems().size());
        assertEquals(saved, saved.getItems().get(0).getPrescription());
    }

    @Test
    void shouldRejectPrescriptionCreationByPatient() {
        ApiException error = assertThrows(ApiException.class,
                () -> service.create(new AuthenticatedUser(11L, "patient@example.test", "PATIENT"), request()));

        assertEquals(403, error.getStatus().value());
        verify(appointmentLookupService, never()).requireEligibleAppointment(any(), any());
    }

    @Test
    void shouldRejectSecondActivePrescriptionForAppointment() {
        AppointmentSnapshot appointment = new AppointmentSnapshot();
        appointment.setId(9L);
        appointment.setDoctorUserId(22L);
        when(appointmentLookupService.requireEligibleAppointment(9L, 22L)).thenReturn(appointment);
        when(prescriptionRepository.lockActiveByAppointmentId(eq(9L), eq(PrescriptionStatus.ACTIVE)))
                .thenReturn(Optional.of(new Prescription()));

        ApiException error = assertThrows(ApiException.class, () -> service.create(doctor, request()));

        assertEquals(409, error.getStatus().value());
        verify(prescriptionRepository, never()).save(any());
    }

    @Test
    void shouldCancelOwnPrescriptionAndStoreReason() {
        Prescription prescription = new Prescription();
        prescription.setDoctorUserId(22L);
        prescription.setPatientUserId(11L);
        prescription.setStatus(PrescriptionStatus.ACTIVE);
        when(prescriptionRepository.findWithItemsById(15L)).thenReturn(Optional.of(prescription));
        when(prescriptionRepository.save(any(Prescription.class))).thenAnswer(call -> call.getArgument(0));
        CancelPrescriptionRequest request = new CancelPrescriptionRequest();
        request.setReason("duplicate entry");

        service.cancel(doctor, 15L, request);

        assertEquals(PrescriptionStatus.CANCELLED, prescription.getStatus());
        assertEquals("duplicate entry", prescription.getCancellationReason());
        assertNotNull(prescription.getCancelledAt());
    }

    @Test
    void shouldDenyPrescriptionCancellationByDifferentDoctor() {
        Prescription prescription = new Prescription();
        prescription.setDoctorUserId(99L);
        prescription.setPatientUserId(11L);
        prescription.setStatus(PrescriptionStatus.ACTIVE);
        when(prescriptionRepository.findWithItemsById(15L)).thenReturn(Optional.of(prescription));

        ApiException error = assertThrows(ApiException.class, () -> service.cancel(doctor, 15L, null));

        assertEquals(403, error.getStatus().value());
        verify(prescriptionRepository, never()).save(any());
    }

    private CreatePrescriptionRequest request() {
        PrescriptionItemRequest item = new PrescriptionItemRequest();
        item.setMedicineName(" Medicine ");
        item.setDosage(" 1 tablet ");
        item.setFrequency(" Once daily ");
        item.setDuration(" 5 days ");
        CreatePrescriptionRequest request = new CreatePrescriptionRequest();
        request.setAppointmentId(9L);
        request.setDiagnosis(" Diagnosis ");
        request.setInstructions("  ");
        request.setItems(List.of(item));
        return request;
    }
}
