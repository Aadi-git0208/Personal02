package com.medicurex.profile.service;

import com.medicurex.profile.dto.DoctorProfileRequest;
import com.medicurex.profile.dto.PatientProfileRequest;
import com.medicurex.profile.exception.ApiException;
import com.medicurex.profile.model.ApprovalStatus;
import com.medicurex.profile.model.DoctorProfile;
import com.medicurex.profile.model.PatientProfile;
import com.medicurex.profile.repository.DoctorProfileRepository;
import com.medicurex.profile.repository.PatientProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfileServicesTest {

    @Mock private PatientProfileRepository patientProfileRepository;
    @Mock private DoctorProfileRepository doctorProfileRepository;

    private PatientProfileService patientService;
    private DoctorProfileService doctorService;
    private AdminProfileService adminService;

    @BeforeEach
    void setUp() {
        patientService = new PatientProfileService(patientProfileRepository);
        doctorService = new DoctorProfileService(doctorProfileRepository);
        adminService = new AdminProfileService(patientProfileRepository, doctorProfileRepository);
    }

    @Test
    void shouldCreatePatientProfileAndNormalizeOptionalFields() {
        when(patientProfileRepository.findByAuthUserId(12L)).thenReturn(Optional.empty());
        when(patientProfileRepository.save(any(PatientProfile.class))).thenAnswer(call -> call.getArgument(0));

        var result = patientService.upsertMine(12L, patientRequest());

        assertTrue(result.created());
        ArgumentCaptor<PatientProfile> captor = ArgumentCaptor.forClass(PatientProfile.class);
        verify(patientProfileRepository).save(captor.capture());
        assertEquals(12L, captor.getValue().getAuthUserId());
        assertEquals("Patient Example", captor.getValue().getFullName());
        assertEquals("A+", captor.getValue().getBloodGroup());
    }

    @Test
    void shouldReportNotFoundWhenPatientProfileIsMissing() {
        when(patientProfileRepository.findByAuthUserId(12L)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> patientService.getMine(12L));

        assertEquals(404, error.getStatus().value());
    }

    @Test
    void shouldCreatePendingDoctorAndDeduplicateAvailabilitySlots() {
        when(doctorProfileRepository.findByAuthUserId(22L)).thenReturn(Optional.empty());
        when(doctorProfileRepository.save(any(DoctorProfile.class))).thenAnswer(call -> call.getArgument(0));

        var result = doctorService.upsertMine(22L, doctorRequest());

        assertTrue(result.created());
        ArgumentCaptor<DoctorProfile> captor = ArgumentCaptor.forClass(DoctorProfile.class);
        verify(doctorProfileRepository).save(captor.capture());
        DoctorProfile saved = captor.getValue();
        assertEquals(ApprovalStatus.PENDING, saved.getApprovalStatus());
        assertTrue(saved.isProfileCompleted());
        assertEquals(List.of("Morning", "Afternoon"), saved.getAvailabilitySlots());
    }

    @Test
    void shouldRejectAdminProfileLookupWhenNeitherProfileExists() {
        when(patientProfileRepository.findByAuthUserId(33L)).thenReturn(Optional.empty());
        when(doctorProfileRepository.findByAuthUserId(33L)).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> adminService.getByAuthUserId(33L));

        assertEquals(404, error.getStatus().value());
    }

    @Test
    void shouldUpdateDoctorApprovalState() {
        DoctorProfile doctor = new DoctorProfile();
        doctor.setAuthUserId(22L);
        doctor.setApprovalStatus(ApprovalStatus.PENDING);
        when(doctorProfileRepository.findByAuthUserId(22L)).thenReturn(Optional.of(doctor));
        when(doctorProfileRepository.save(any(DoctorProfile.class))).thenAnswer(call -> call.getArgument(0));

        var response = doctorService.updateApproval(22L, ApprovalStatus.APPROVED);

        assertEquals(ApprovalStatus.APPROVED, doctor.getApprovalStatus());
        assertEquals(ApprovalStatus.APPROVED, response.getApprovalStatus());
    }

    @Test
    void shouldRejectMissingApprovalState() {
        ApiException error = assertThrows(ApiException.class, () -> doctorService.updateApproval(22L, null));

        assertEquals(400, error.getStatus().value());
    }

    private PatientProfileRequest patientRequest() {
        PatientProfileRequest request = new PatientProfileRequest();
        request.setFullName(" Patient Example ");
        request.setPhoneNumber("1234567890");
        request.setDateOfBirth(LocalDate.of(1990, 1, 1));
        request.setGender(" FEMALE ");
        request.setAddress("  ");
        request.setBloodGroup(" A+ ");
        return request;
    }

    private DoctorProfileRequest doctorRequest() {
        DoctorProfileRequest request = new DoctorProfileRequest();
        request.setFullName(" Dr Example ");
        request.setSpecialization(" General ");
        request.setQualifications(" MBBS ");
        request.setExperienceYears(10);
        request.setConsultationFee(new BigDecimal("25.00"));
        request.setClinicAddress(" Clinic ");
        request.setPhoneNumber("1234567890");
        request.setAvailabilitySlots(java.util.Arrays.asList(" Morning ", "Morning", "", null, "Afternoon"));
        return request;
    }
}
