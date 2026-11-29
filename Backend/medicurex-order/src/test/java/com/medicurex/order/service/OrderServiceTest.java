package com.medicurex.order.service;

import com.medicurex.order.client.CatalogLookupService;
import com.medicurex.order.client.MedicineSnapshot;
import com.medicurex.order.client.StockReservationService;
import com.medicurex.order.dto.CancelOrderRequest;
import com.medicurex.order.dto.CreateOrderRequest;
import com.medicurex.order.dto.OrderItemRequest;
import com.medicurex.order.dto.StatusUpdateRequest;
import com.medicurex.order.exception.ApiException;
import com.medicurex.order.model.OrderItem;
import com.medicurex.order.model.OrderStatus;
import com.medicurex.order.model.PharmacyOrder;
import com.medicurex.order.repository.OrderRepository;
import com.medicurex.order.security.AuthenticatedUser;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CatalogLookupService catalogLookupService;

    @Mock
    private StockReservationService stockReservationService;

    private OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(
                orderRepository,
                catalogLookupService,
                stockReservationService,
                new BigDecimal("40.00")
        );
    }

    @Test
    void shouldUseCatalogPriceAndConfiguredDeliveryFee() {

        when(catalogLookupService.requireOrderable(8L))
                .thenReturn(medicine(8L, "12.34"));

        when(orderRepository.save(any(PharmacyOrder.class)))
                .thenAnswer(call -> call.getArgument(0));

        CreateOrderRequest request = request(List.of(item(8L, 2)));

        var response = service.create(
                new AuthenticatedUser(
                        5L,
                        "patient@example.test",
                        "PATIENT"
                ),
                request
        );

        assertEquals(OrderStatus.CONFIRMED, response.getStatus());
        assertEquals(new BigDecimal("24.68"), response.getSubtotal());
        assertEquals(new BigDecimal("40.00"), response.getDeliveryFee());
        assertEquals(new BigDecimal("64.68"), response.getTotalAmount());

        verify(stockReservationService).reserve(
                eq(8L),
                eq(2),
                anyString()
        );
    }

    @Test
    void shouldRejectDuplicateLinesThatExceedQuantityLimitBeforeCatalogLookup() {

        CreateOrderRequest request = request(
                List.of(
                        item(8L, 60),
                        item(8L, 41)
                )
        );

        ApiException error = assertThrows(
                ApiException.class,
                () -> service.create(
                        new AuthenticatedUser(
                                5L,
                                "patient@example.test",
                                "PATIENT"
                        ),
                        request
                )
        );

        assertEquals(400, error.getStatus().value());

        verify(catalogLookupService, never())
                .requireOrderable(any());
    }

    @Test
    void shouldRejectOrderCreationByNonPatient() {

        ApiException error = assertThrows(
                ApiException.class,
                () -> service.create(
                        new AuthenticatedUser(
                                5L,
                                "doctor@example.test",
                                "DOCTOR"
                        ),
                        request(List.of(item(8L, 1)))
                )
        );

        assertEquals(403, error.getStatus().value());

        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldReleaseEarlierReservationsWhenLaterReservationFails() {

        when(catalogLookupService.requireOrderable(8L))
                .thenReturn(medicine(8L, "5.00"));

        when(catalogLookupService.requireOrderable(9L))
                .thenReturn(medicine(9L, "7.00"));

        /*
         * Allow reservation for medicine 8.
         * Throw an exception when reservation for medicine 9 is attempted.
         */
        doAnswer(invocation -> {

            Long medicineId = invocation.getArgument(0);

            if (medicineId.equals(9L)) {
                throw new IllegalStateException("reservation failed");
            }

            return null;

        }).when(stockReservationService)
                .reserve(
                        any(Long.class),
                        any(Integer.class),
                        anyString()
                );

        assertThrows(
                IllegalStateException.class,
                () -> service.create(
                        new AuthenticatedUser(
                                5L,
                                "patient@example.test",
                                "PATIENT"
                        ),
                        request(
                                List.of(
                                        item(9L, 1),
                                        item(8L, 1)
                                )
                        )
                )
        );

        // Medicine 8 should be reserved before medicine 9.
        verify(stockReservationService).reserve(
                eq(8L),
                eq(1),
                anyString()
        );

        // Medicine 8 should be released after medicine 9 fails.
        verify(stockReservationService).releaseQuietly(
                eq(8L),
                anyString()
        );

        // No order should be saved after the reservation failure.
        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldRejectReusingIdempotencyKeyForDifferentPayload() {

        PharmacyOrder existing = new PharmacyOrder();
        existing.setPayloadHash("different-payload");

        when(
                orderRepository.findByPatientUserIdAndIdempotencyKey(
                        5L,
                        "checkout-1"
                )
        ).thenReturn(java.util.Optional.of(existing));

        CreateOrderRequest request = request(
                List.of(item(8L, 1))
        );

        request.setIdempotencyKey("checkout-1");

        ApiException error = assertThrows(
                ApiException.class,
                () -> service.create(
                        new AuthenticatedUser(
                                5L,
                                "patient@example.test",
                                "PATIENT"
                        ),
                        request
                )
        );

        assertEquals(409, error.getStatus().value());

        verify(catalogLookupService, never())
                .requireOrderable(any());
    }

    @Test
    void shouldRejectInvalidAdminStatusTransition() {

        PharmacyOrder order = new PharmacyOrder();
        order.setStatus(OrderStatus.SHIPPED);

        when(orderRepository.lockById(77L))
                .thenReturn(java.util.Optional.of(order));

        StatusUpdateRequest request = new StatusUpdateRequest();
        request.setStatus(OrderStatus.CANCELLED);

        ApiException error = assertThrows(
                ApiException.class,
                () -> service.updateStatus(77L, request)
        );

        assertEquals(409, error.getStatus().value());

        verify(orderRepository, never()).save(any());
    }

    @Test
    void shouldReleaseReservedStockWhenPatientCancelsOrder() {

        PharmacyOrder order = new PharmacyOrder();
        order.setPatientUserId(5L);
        order.setStatus(OrderStatus.CONFIRMED);
        order.setStockReserved(true);
        order.setReservationScope("scope-1");

        OrderItem orderItem = new OrderItem();
        orderItem.setMedicineId(8L);

        order.addItem(orderItem);

        when(orderRepository.lockById(77L))
                .thenReturn(java.util.Optional.of(order));

        when(orderRepository.findWithItemsById(null))
                .thenReturn(java.util.Optional.empty());

        when(orderRepository.save(any(PharmacyOrder.class)))
                .thenAnswer(call -> call.getArgument(0));

        CancelOrderRequest request = new CancelOrderRequest();
        request.setReason("  no longer needed  ");

        var response = service.cancel(
                new AuthenticatedUser(
                        5L,
                        "patient@example.test",
                        "PATIENT"
                ),
                77L,
                request
        );

        assertEquals(OrderStatus.CANCELLED, response.getStatus());
        assertEquals(
                "no longer needed",
                response.getCancellationReason()
        );

        verify(stockReservationService).release(
                8L,
                "reserve:5:scope-1:8"
        );
    }

    private CreateOrderRequest request(List<OrderItemRequest> items) {

        CreateOrderRequest request = new CreateOrderRequest();

        request.setItems(items);
        request.setRecipientName(" Patient Example ");
        request.setPhone("1234567890");
        request.setAddress("  1 Main Street  ");

        return request;
    }

    private OrderItemRequest item(Long medicineId, int quantity) {

        OrderItemRequest item = new OrderItemRequest();

        item.setMedicineId(medicineId);
        item.setQuantity(quantity);

        return item;
    }

    private MedicineSnapshot medicine(Long id, String price) {

        MedicineSnapshot medicine = new MedicineSnapshot();

        medicine.setId(id);
        medicine.setName("Example medicine");
        medicine.setStrength("10 mg");
        medicine.setDosageForm("TABLET");
        medicine.setUnitPrice(new BigDecimal(price));

        return medicine;
    }
}
