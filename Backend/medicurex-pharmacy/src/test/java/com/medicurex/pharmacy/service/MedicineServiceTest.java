package com.medicurex.pharmacy.service;

import com.medicurex.pharmacy.dto.StockAdjustRequest;
import com.medicurex.pharmacy.exception.ApiException;
import com.medicurex.pharmacy.model.AvailabilityStatus;
import com.medicurex.pharmacy.model.Medicine;
import com.medicurex.pharmacy.model.StockAdjustment;
import com.medicurex.pharmacy.dto.StockReleaseRequest;
import com.medicurex.pharmacy.repository.MedicineRepository;
import com.medicurex.pharmacy.repository.StockAdjustmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicineServiceTest {

    @Mock private MedicineRepository medicineRepository;
    @Mock private StockAdjustmentRepository stockAdjustmentRepository;

    private MedicineService service;

    @BeforeEach
    void setUp() {
        service = new MedicineService(medicineRepository, stockAdjustmentRepository);
    }

    @Test
    void shouldReserveStockAndPersistAdjustment() {
        Medicine medicine = medicine(10, AvailabilityStatus.ACTIVE);
        when(stockAdjustmentRepository.existsByOperationKey("checkout-1")).thenReturn(false);
        when(medicineRepository.lockById(4L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(any(Medicine.class))).thenAnswer(call -> call.getArgument(0));
        StockAdjustRequest request = new StockAdjustRequest();
        request.setDelta(-3);
        request.setOperationKey(" checkout-1 ");

        var response = service.adjustStock(4L, request);

        assertEquals(7, response.getStockQuantity());
        assertEquals(AvailabilityStatus.ACTIVE, response.getStatus());
        ArgumentCaptor<com.medicurex.pharmacy.model.StockAdjustment> captor =
                ArgumentCaptor.forClass(com.medicurex.pharmacy.model.StockAdjustment.class);
        verify(stockAdjustmentRepository).save(captor.capture());
        assertEquals("checkout-1", captor.getValue().getOperationKey());
        assertEquals(-3, captor.getValue().getDelta());
    }

    @Test
    void shouldRejectReservationWhenStockIsInsufficient() {
        when(stockAdjustmentRepository.existsByOperationKey("checkout-2")).thenReturn(false);
        when(medicineRepository.lockById(4L)).thenReturn(Optional.of(medicine(2, AvailabilityStatus.ACTIVE)));
        StockAdjustRequest request = new StockAdjustRequest();
        request.setDelta(-3);
        request.setOperationKey("checkout-2");

        ApiException error = assertThrows(ApiException.class, () -> service.adjustStock(4L, request));

        assertEquals(409, error.getStatus().value());
        verify(medicineRepository, never()).save(any());
        verify(stockAdjustmentRepository, never()).save(any());
    }

    @Test
    void shouldRejectZeroDelta() {
        when(stockAdjustmentRepository.existsByOperationKey("zero")).thenReturn(false);
        StockAdjustRequest request = new StockAdjustRequest();
        request.setDelta(0);
        request.setOperationKey("zero");

        ApiException error = assertThrows(ApiException.class, () -> service.adjustStock(4L, request));

        assertEquals(400, error.getStatus().value());
        verify(medicineRepository, never()).lockById(any());
    }

    @Test
    void shouldReleasePreviouslyReservedStockAndRemoveAdjustment() {
        Medicine medicine = medicine(7, AvailabilityStatus.ACTIVE);
        StockAdjustment adjustment = new StockAdjustment();
        adjustment.setOperationKey("reserve-4");
        adjustment.setMedicineId(4L);
        adjustment.setDelta(-3);
        when(stockAdjustmentRepository.findByOperationKey("reserve-4")).thenReturn(Optional.of(adjustment));
        when(medicineRepository.lockById(4L)).thenReturn(Optional.of(medicine));
        when(medicineRepository.save(any(Medicine.class))).thenAnswer(call -> call.getArgument(0));
        StockReleaseRequest request = new StockReleaseRequest();
        request.setOperationKey(" reserve-4 ");

        var response = service.releaseStock(4L, request);

        assertEquals(10, response.getStockQuantity());
        verify(stockAdjustmentRepository).delete(adjustment);
    }

    @Test
    void shouldRejectReleaseForNonReservationAdjustment() {
        StockAdjustment adjustment = new StockAdjustment();
        adjustment.setOperationKey("restock-4");
        adjustment.setMedicineId(4L);
        adjustment.setDelta(3);
        when(stockAdjustmentRepository.findByOperationKey("restock-4")).thenReturn(Optional.of(adjustment));
        when(medicineRepository.lockById(4L)).thenReturn(Optional.of(medicine(7, AvailabilityStatus.ACTIVE)));
        StockReleaseRequest request = new StockReleaseRequest();
        request.setOperationKey("restock-4");

        ApiException error = assertThrows(ApiException.class, () -> service.releaseStock(4L, request));

        assertEquals(400, error.getStatus().value());
        verify(medicineRepository, never()).save(any());
    }

    private Medicine medicine(int stock, AvailabilityStatus status) {
        Medicine medicine = new Medicine();
        medicine.setStockQuantity(stock);
        medicine.setStatus(status);
        return medicine;
    }
}
