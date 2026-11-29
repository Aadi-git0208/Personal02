package com.medicurex.prescription.client;

import com.medicurex.prescription.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AppointmentLookupServiceTest {

    @Mock private AppointmentClient appointmentClient;

    @Test
    void shouldAllowPrescriptionForCompletedAppointmentAssignedToDoctor() {
        AppointmentSnapshot appointment = appointment("COMPLETED", 22L);
        when(appointmentClient.getAppointment(9L)).thenReturn(appointment);

        assertSame(appointment, new AppointmentLookupService(appointmentClient).requireEligibleAppointment(9L, 22L));
    }

    @Test
    void shouldRejectCancelledAppointment() {
        when(appointmentClient.getAppointment(9L)).thenReturn(appointment("CANCELLED", 22L));

        ApiException error = assertThrows(ApiException.class,
                () -> new AppointmentLookupService(appointmentClient).requireEligibleAppointment(9L, 22L));

        assertEquals(409, error.getStatus().value());
    }

    @Test
    void shouldRejectAppointmentAssignedToAnotherDoctor() {
        when(appointmentClient.getAppointment(9L)).thenReturn(appointment("CONFIRMED", 44L));

        ApiException error = assertThrows(ApiException.class,
                () -> new AppointmentLookupService(appointmentClient).requireEligibleAppointment(9L, 22L));

        assertEquals(403, error.getStatus().value());
    }

    private AppointmentSnapshot appointment(String status, Long doctorId) {
        AppointmentSnapshot snapshot = new AppointmentSnapshot();
        snapshot.setId(9L);
        snapshot.setPatientUserId(11L);
        snapshot.setDoctorUserId(doctorId);
        snapshot.setStatus(status);
        return snapshot;
    }
}
