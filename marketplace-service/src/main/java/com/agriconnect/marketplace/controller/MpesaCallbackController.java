package com.agriconnect.marketplace.controller;

import com.agriconnect.marketplace.entity.OrderStatus;
import com.agriconnect.marketplace.event.OrderEvent;
import com.agriconnect.marketplace.event.OrderEventPublisher;
import com.agriconnect.marketplace.repository.ListingRepository;
import com.agriconnect.marketplace.repository.OrderRepository;
import com.agriconnect.marketplace.service.MpesaService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/marketplace/mpesa")
@RequiredArgsConstructor
public class MpesaCallbackController {

    private final OrderRepository orderRepository;
    private final ListingRepository listingRepository;
    private final OrderEventPublisher orderEventPublisher;
    private final MpesaService mpesaService;

    @PostMapping("/callback")
    public ResponseEntity<Map<String, String>> handleCallback(
            @RequestBody JsonNode payload) {

        log.info("M-Pesa callback received");

        try {
            // Extract callback data
            JsonNode stkCallback = payload.path("Body").path("stkCallback");

            int resultCode = stkCallback.path("ResultCode").asInt(-1);
            String checkoutRequestId = stkCallback.path("CheckoutRequestID").asText(null);
            if (checkoutRequestId == null ||
                    orderRepository.findByMpesaCheckoutRequestId(checkoutRequestId).isEmpty()) {
                log.warn("Ignoring callback for unknown M-Pesa checkout");
                return ResponseEntity.ok(Map.of("ResultCode", "0", "ResultDesc", "Accepted"));
            }
            Map<String, Object> verified = mpesaService.querySTKPush(checkoutRequestId);
            Object verifiedResult = verified == null ? null : verified.get("ResultCode");

            if (resultCode == 0 && "0".equals(String.valueOf(verifiedResult))) {
                String mpesaReceiptNumber = null;
                Double amount = null;
                String phoneNumber = null;
                JsonNode items = stkCallback.path("CallbackMetadata").path("Item");
                if (items.isArray()) {
                    for (JsonNode item : items) {
                        String name = item.path("Name").asText();
                        JsonNode value = item.path("Value");
                        switch (name) {
                            case "MpesaReceiptNumber" ->
                                    mpesaReceiptNumber = value.asText(null);
                            case "Amount" ->
                                    amount = value.isNumber() ? value.doubleValue() : null;
                            case "PhoneNumber" ->
                                    phoneNumber = value.asText(null);
                        }
                    }
                }

                log.info("Payment successful — Receipt: {} Amount: {} Phone: {}",
                        mpesaReceiptNumber, amount, phoneNumber);
                confirmOrder(checkoutRequestId, amount, mpesaReceiptNumber);

            } else if (resultCode != 0 && verifiedResult != null &&
                    !"0".equals(String.valueOf(verifiedResult))) {
                // Payment failed or cancelled
                String resultDesc = stkCallback.path("ResultDesc").asText("Payment failed");
                log.warn("M-Pesa payment failed: {}", resultDesc);
                orderRepository.findByMpesaCheckoutRequestId(checkoutRequestId)
                        .filter(order -> order.getStatus() == OrderStatus.PENDING_PAYMENT)
                        .ifPresent(order -> {
                            order.setStatus(OrderStatus.FAILED);
                            orderRepository.save(order);
                        });
            } else {
                log.warn("M-Pesa callback could not be verified for checkout {}", checkoutRequestId);
            }

        } catch (Exception e) {
            log.error("Error processing M-Pesa callback: {}",
                    e.getMessage());
        }

        // Always return success to Safaricom
        return ResponseEntity.ok(Map.of("ResultCode", "0",
                "ResultDesc", "Accepted"));
    }

    private void confirmOrder(String checkoutRequestId, Double amount, String receiptNumber) {
        try {
            orderRepository.findByMpesaCheckoutRequestId(checkoutRequestId)
                    .filter(order -> order.getStatus() == OrderStatus.PENDING_PAYMENT)
                    .filter(order -> amount != null &&
                            order.getTotalAmount().setScale(0, java.math.RoundingMode.CEILING)
                                    .compareTo(java.math.BigDecimal.valueOf(amount).setScale(0, java.math.RoundingMode.HALF_UP)) == 0)
                    .ifPresent(order -> {
                        order.setStatus(OrderStatus.CONFIRMED);
                        orderRepository.save(order);

                        // Update listing quantity
                        listingRepository.findById(order.getListingId())
                                .ifPresent(listing -> {
                                    listing.setQuantityAvailable(
                                            listing.getQuantityAvailable()
                                                    - order.getQuantity());
                                    listingRepository.save(listing);
                                });

                        // Publish Kafka event
                        orderEventPublisher.publish(OrderEvent.builder()
                                .orderId(order.getId().toString())
                                .listingId(order.getListingId().toString())
                                .buyerId(order.getBuyerId())
                                .buyerEmail(order.getBuyerEmail())
                                .buyerPhone(order.getBuyerPhone())
                                .totalAmount(order.getTotalAmount())
                                .status("ORDER_CONFIRMED")
                                .timestamp(LocalDateTime.now())
                                .build());

                        log.info("Order {} confirmed via M-Pesa receipt {}",
                                order.getId(), receiptNumber);
                    });

        } catch (Exception e) {
            log.error("Failed to confirm order: {}", e.getMessage());
        }
    }
}
