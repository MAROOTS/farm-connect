package com.agriconnect.marketplace.controller;

import com.agriconnect.marketplace.entity.Listing;
import com.agriconnect.marketplace.entity.Order;
import com.agriconnect.marketplace.entity.OrderStatus;
import com.agriconnect.marketplace.event.OrderEventPublisher;
import com.agriconnect.marketplace.repository.ListingRepository;
import com.agriconnect.marketplace.repository.OrderRepository;
import com.agriconnect.marketplace.service.MpesaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MpesaCallbackControllerTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final ListingRepository listings = mock(ListingRepository.class);
    private final OrderEventPublisher events = mock(OrderEventPublisher.class);
    private final MpesaService mpesa = mock(MpesaService.class);
    private final MpesaCallbackController controller =
            new MpesaCallbackController(orders, listings, events, mpesa);
    private final ObjectMapper mapper = new ObjectMapper();
    private final UUID listingId = UUID.randomUUID();
    private final Order order = Order.builder().id(UUID.randomUUID()).listingId(listingId)
            .buyerId("buyer-1").buyerEmail("buyer@example.test").buyerPhone("254700000001")
            .quantity(2.0).totalAmount(new BigDecimal("20.00"))
            .status(OrderStatus.PENDING_PAYMENT).mpesaCheckoutRequestId("ws_CO_123").build();

    @Test
    void confirmsOnlyVerifiedSuccessfulPaymentAndReducesStock() throws Exception {
        when(orders.findByMpesaCheckoutRequestId("ws_CO_123")).thenReturn(Optional.of(order));
        when(mpesa.querySTKPush("ws_CO_123")).thenReturn(Map.of("ResultCode", "0"));
        Listing listing = Listing.builder().id(listingId).quantityAvailable(5.0).build();
        when(listings.findById(listingId)).thenReturn(Optional.of(listing));

        controller.handleCallback(mapper.readTree(successPayload()));

        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertEquals(3.0, listing.getQuantityAvailable());
        verify(orders).save(order);
        verify(events).publish(argThat(event -> "ORDER_CONFIRMED".equals(event.getStatus())));
    }

    @Test
    void marksVerifiedFailedPaymentAsFailed() throws Exception {
        when(orders.findByMpesaCheckoutRequestId("ws_CO_123")).thenReturn(Optional.of(order));
        when(mpesa.querySTKPush("ws_CO_123")).thenReturn(Map.of("ResultCode", "1032"));
        String payload = "{\"Body\":{\"stkCallback\":{\"ResultCode\":1032,\"ResultDesc\":\"Cancelled\",\"CheckoutRequestID\":\"ws_CO_123\"}}}";

        controller.handleCallback(mapper.readTree(payload));

        assertEquals(OrderStatus.FAILED, order.getStatus());
        verify(orders).save(order);
        verifyNoInteractions(listings, events);
    }

    @Test
    void ignoresUnknownCheckoutWithoutQueryingProvider() throws Exception {
        when(orders.findByMpesaCheckoutRequestId("unknown")).thenReturn(Optional.empty());
        String payload = "{\"Body\":{\"stkCallback\":{\"ResultCode\":0,\"CheckoutRequestID\":\"unknown\"}}}";

        controller.handleCallback(mapper.readTree(payload));

        verifyNoInteractions(mpesa, listings, events);
    }

    private String successPayload() {
        return "{\"Body\":{\"stkCallback\":{\"ResultCode\":0,\"CheckoutRequestID\":\"ws_CO_123\",\"CallbackMetadata\":{\"Item\":[{\"Name\":\"Amount\",\"Value\":20},{\"Name\":\"MpesaReceiptNumber\",\"Value\":\"QAB123\"}]}}}}";
    }
}
