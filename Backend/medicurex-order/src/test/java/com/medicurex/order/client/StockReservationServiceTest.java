package com.medicurex.order.client;

import com.medicurex.order.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class StockReservationServiceTest {

    @Mock private PharmacyStockClient pharmacyStockClient;

    @Test
    void shouldTranslateReservationClientFailureToBadGateway() {
        doThrow(new IllegalStateException("offline"))
                .when(pharmacyStockClient).adjustStock(org.mockito.ArgumentMatchers.eq(8L),
                        org.mockito.ArgumentMatchers.any(StockAdjustRequest.class));

        ApiException error = assertThrows(ApiException.class,
                () -> new StockReservationService(pharmacyStockClient).reserve(8L, 2, "reserve-key"));

        assertEquals(502, error.getStatus().value());
    }

    @Test
    void shouldSwallowFailureWhenReleasingCompensationQuietly() {
        doThrow(new IllegalStateException("offline"))
                .when(pharmacyStockClient).releaseStock(org.mockito.ArgumentMatchers.eq(8L),
                        org.mockito.ArgumentMatchers.any(StockReleaseRequest.class));

        assertDoesNotThrow(() -> new StockReservationService(pharmacyStockClient)
                .releaseQuietly(8L, "reserve-key"));
        verify(pharmacyStockClient).releaseStock(org.mockito.ArgumentMatchers.eq(8L),
                org.mockito.ArgumentMatchers.any(StockReleaseRequest.class));
    }
}
