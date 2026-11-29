package com.medicurex.order.client;

import com.medicurex.order.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogLookupServiceTest {

    @Mock private PharmacyCatalogClient pharmacyCatalogClient;

    @Test
    void shouldReturnActiveNonPrescriptionMedicine() {
        MedicineSnapshot medicine = medicine(" active ", false);
        when(pharmacyCatalogClient.getMedicine(8L)).thenReturn(medicine);

        assertSame(medicine, new CatalogLookupService(pharmacyCatalogClient).requireOrderable(8L));
    }

    @Test
    void shouldRejectPrescriptionRequiredMedicine() {
        when(pharmacyCatalogClient.getMedicine(8L)).thenReturn(medicine("ACTIVE", true));

        ApiException error = assertThrows(ApiException.class,
                () -> new CatalogLookupService(pharmacyCatalogClient).requireOrderable(8L));

        assertEquals(409, error.getStatus().value());
    }

    @Test
    void shouldRejectIncompleteCatalogResponse() {
        when(pharmacyCatalogClient.getMedicine(8L)).thenReturn(new MedicineSnapshot());

        ApiException error = assertThrows(ApiException.class,
                () -> new CatalogLookupService(pharmacyCatalogClient).requireOrderable(8L));

        assertEquals(502, error.getStatus().value());
    }

    private MedicineSnapshot medicine(String status, boolean prescriptionRequired) {
        MedicineSnapshot medicine = new MedicineSnapshot();
        medicine.setId(8L);
        medicine.setName("Example medicine");
        medicine.setUnitPrice(new BigDecimal("5.00"));
        medicine.setStatus(status);
        medicine.setPrescriptionRequired(prescriptionRequired);
        return medicine;
    }
}
