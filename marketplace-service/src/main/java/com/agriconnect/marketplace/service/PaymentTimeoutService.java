package com.agriconnect.marketplace.service;

import com.agriconnect.marketplace.entity.OrderStatus;
import com.agriconnect.marketplace.repository.OrderRepository;
import com.agriconnect.marketplace.repository.ListingRepository;
import com.agriconnect.marketplace.event.OrderEvent;
import com.agriconnect.marketplace.event.OrderEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentTimeoutService {
    private final OrderRepository orderRepository;
    private final ListingRepository listingRepository;
    private final MpesaService mpesaService;
    private final OrderEventPublisher orderEventPublisher;

    @Scheduled(fixedDelay = 60000)
    public void expireTimedOutPayments() {
        var cutoff = LocalDateTime.now().minusMinutes(10);
        var expired = orderRepository.findByStatusAndCreatedAtBefore(OrderStatus.PENDING_PAYMENT, cutoff);
        for (var order : expired) {
            if (order.getMpesaCheckoutRequestId() == null) {
                order.setStatus(OrderStatus.FAILED);
                orderRepository.save(order);
                continue;
            }
            var result = mpesaService.querySTKPush(order.getMpesaCheckoutRequestId());
            Object resultCode = result == null ? null : result.get("ResultCode");
            if (resultCode == null) {
                if (order.getCreatedAt().isBefore(LocalDateTime.now().minusMinutes(30))) {
                    order.setStatus(OrderStatus.FAILED);
                    orderRepository.save(order);
                }
                continue;
            }
            if ("0".equals(String.valueOf(resultCode))) {
                order.setStatus(OrderStatus.CONFIRMED);
                orderRepository.save(order);
                listingRepository.findById(order.getListingId()).ifPresent(listing -> {
                    listing.setQuantityAvailable(listing.getQuantityAvailable() - order.getQuantity());
                    listingRepository.save(listing);
                });
                orderEventPublisher.publish(OrderEvent.builder()
                        .orderId(order.getId().toString()).listingId(order.getListingId().toString())
                        .buyerId(order.getBuyerId()).buyerEmail(order.getBuyerEmail())
                        .buyerPhone(order.getBuyerPhone()).totalAmount(order.getTotalAmount())
                        .status("ORDER_CONFIRMED").timestamp(LocalDateTime.now()).build());
            } else {
                order.setStatus(OrderStatus.FAILED);
                orderRepository.save(order);
            }
        }
    }
}
