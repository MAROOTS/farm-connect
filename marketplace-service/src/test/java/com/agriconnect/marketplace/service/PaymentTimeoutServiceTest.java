package com.agriconnect.marketplace.service;

import com.agriconnect.marketplace.entity.Order;
import com.agriconnect.marketplace.entity.OrderStatus;
import com.agriconnect.marketplace.event.OrderEventPublisher;
import com.agriconnect.marketplace.repository.ListingRepository;
import com.agriconnect.marketplace.repository.OrderRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentTimeoutServiceTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final ListingRepository listings = mock(ListingRepository.class);
    private final MpesaService mpesa = mock(MpesaService.class);
    private final OrderEventPublisher events = mock(OrderEventPublisher.class);
    private final PaymentTimeoutService service =
            new PaymentTimeoutService(orders, listings, mpesa, events);

    @Test
    void providerFailureExpiresPendingOrder() {
        Order order = pendingOrder(LocalDateTime.now().minusMinutes(12), "checkout-1");
        when(orders.findByStatusAndCreatedAtBefore(eq(OrderStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(order));
        when(mpesa.querySTKPush("checkout-1")).thenReturn(Map.of("ResultCode", "1032"));

        service.expireTimedOutPayments();

        assertEquals(OrderStatus.FAILED, order.getStatus());
        verify(orders).save(order);
        verifyNoInteractions(listings, events);
    }

    @Test
    void providerSuccessIsReconciledAfterMissingCallback() {
        Order order = pendingOrder(LocalDateTime.now().minusMinutes(12), "checkout-2");
        when(orders.findByStatusAndCreatedAtBefore(eq(OrderStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(order));
        when(mpesa.querySTKPush("checkout-2")).thenReturn(Map.of("ResultCode", "0"));

        service.expireTimedOutPayments();

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        verify(orders).save(order);
        verify(events).publish(argThat(event -> "ORDER_CONFIRMED".equals(event.getStatus())));
    }

    @Test
    void leavesUnresolvedRecentPaymentPendingForAnotherQuery() {
        Order order = pendingOrder(LocalDateTime.now().minusMinutes(12), "checkout-3");
        when(orders.findByStatusAndCreatedAtBefore(eq(OrderStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(order));
        when(mpesa.querySTKPush("checkout-3")).thenReturn(null);

        service.expireTimedOutPayments();

        assertEquals(OrderStatus.PENDING_PAYMENT, order.getStatus());
        verify(orders, never()).save(order);
    }

    @Test
    void marksLongTimedOutUnresolvedPaymentFailed() {
        Order order = pendingOrder(LocalDateTime.now().minusMinutes(31), "checkout-4");
        when(orders.findByStatusAndCreatedAtBefore(eq(OrderStatus.PENDING_PAYMENT), any()))
                .thenReturn(List.of(order));
        when(mpesa.querySTKPush("checkout-4")).thenReturn(null);

        service.expireTimedOutPayments();

        assertEquals(OrderStatus.FAILED, order.getStatus());
        verify(orders).save(order);
    }

    private Order pendingOrder(LocalDateTime createdAt, String checkoutId) {
        return Order.builder().id(UUID.randomUUID()).listingId(UUID.randomUUID())
                .buyerId("buyer").buyerPhone("254700000001").buyerEmail("buyer@example.test")
                .quantity(1.0).totalAmount(new java.math.BigDecimal("50"))
                .status(OrderStatus.PENDING_PAYMENT).createdAt(createdAt)
                .mpesaCheckoutRequestId(checkoutId).build();
    }
}
