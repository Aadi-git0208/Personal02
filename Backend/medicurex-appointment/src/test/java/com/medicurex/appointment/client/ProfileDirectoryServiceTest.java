package com.medicurex.appointment.client;

import com.medicurex.appointment.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileDirectoryServiceTest {

    @Mock private ProfileDoctorClient profileDoctorClient;

    @Test
    void shouldReturnApprovedDoctorFromProfileClient() {
        ApprovedDoctorDirectory doctor = new ApprovedDoctorDirectory();
        doctor.setAuthUserId(22L);
        when(profileDoctorClient.getApprovedDoctor(7L)).thenReturn(doctor);

        assertEquals(doctor, new ProfileDirectoryService(profileDoctorClient).requireApprovedDoctor(7L));
    }

    @Test
    void shouldFailSafeWhenProfileResponseIsIncomplete() {
        ApprovedDoctorDirectory doctor = new ApprovedDoctorDirectory();
        when(profileDoctorClient.getApprovedDoctor(7L)).thenReturn(doctor);

        ApiException error = assertThrows(ApiException.class,
                () -> new ProfileDirectoryService(profileDoctorClient).requireApprovedDoctor(7L));

        assertEquals(502, error.getStatus().value());
    }
}
